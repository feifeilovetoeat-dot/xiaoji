import SwiftUI
import AVKit
struct Record: Codable {
    let film: Film
    var episode: Int = 0
    var seconds: Double = 0
    var site: Int = 0
    var priority: Int? = nil
}
@MainActor final class Library: ObservableObject {
    @Published var favorites = [Film]()
    @Published var recent = [Record]()
    @Published var sources:SourceList {
        didSet {prefs.set(try? JSONEncoder().encode(sources),forKey:"sources.v1")}
    }
    let prefs: UserDefaults
    init(_ saved: UserDefaults = .standard) {
        prefs=saved
        let d=JSONDecoder()
        sources=(try? d.decode(SourceList.self,from:saved.data(forKey:"sources.v1") ?? Data())) ?? SourceList()
        favorites=(try? d.decode([Film].self,from:prefs.data(forKey:"favorites") ?? Data())) ?? []
        recent=(try? d.decode([Record].self,from:prefs.data(forKey:"recent") ?? Data())) ?? []
    }
    func record(_ film:Film) -> Record? { recent.first { $0.film.id == film.id } }
    func liked(_ film:Film) -> Bool { favorites.contains { $0.id == film.id } }
    func toggle(_ film:Film) {
        if liked(film) { favorites.removeAll { $0.id == film.id } } else { favorites.insert(film,at:0) }
        prefs.set(try? JSONEncoder().encode(favorites),forKey:"favorites")
    }
    func store(_ entry:Record) {
        recent=[entry]+Array(recent.filter { $0.film.id != entry.film.id }.prefix(99))
        prefs.set(try? JSONEncoder().encode(recent),forKey:"recent")
    }
}
@MainActor final class Playback: ObservableObject {
    let av=AVPlayer()
    let library: Library
    let film: Film
    @Published var entries = [Episode]()
    @Published var index=0
    @Published var site=0
    @Published var note=""
    @Published var loading=true
    var offset: Double = 0
    var task: Task<Void,Never>?
    var generation=0
    var observing: NSKeyValueObservation?
    var ending: NSObjectProtocol?
    private var remaining=[Int]()
    init(_ movie:Film,_ library:Library) {
        film=movie; self.library=library
        let sources=library.sources
        site=sources.preferred
        if let info=library.record(movie) {
            index=info.episode;offset=info.seconds
            if (info.priority ?? 0)==sources.preferred,sources.site(info.site) != nil {site=info.site}
        }
    }
    func start() { connect(site,allowBackup:true) }
    func connect(_ target:Int,allowBackup:Bool=false) {
        remaining=allowBackup ? library.sources.ordered.map(\.id).filter{$0 != target} : []
        load(target)
    }
    private func load(_ target:Int) {
        save(); clear()
        guard let source=library.sources.site(target) else {fail();return}
        site=target; loading=true;note="";entries=[]
        let token=generation
        task=Task { [weak self,film] in
            let result=await Catalog.lookup(film,source)
            guard let self,token == self.generation,!Task.isCancelled else {return}
            guard let result else {self.fail();return}
            self.entries=result.episodes
            guard self.entries.indices.contains(self.index) else {
                if !self.remaining.isEmpty {self.fail();return}
                self.loading=false;self.note="此片源没有对应集数，请在右侧重新选集";return
            }
            self.play(self.index,at:self.offset)
        }
    }
    func fail() {
        if !remaining.isEmpty {let next=remaining.removeFirst();load(next);return}
        loading=false;note="暂时无法播放，请切换片源或重试"
    }
    func play(_ i:Int,at seconds:Double=0) {
        guard entries.indices.contains(i) else {return}
        clear();index=i;offset=seconds;note="";loading=true
        let token=generation
        let item=AVPlayerItem(url:entries[i].url)
        ending=NotificationCenter.default.addObserver(forName:.AVPlayerItemDidPlayToEndTime,object:item,queue:.main) { [weak self] _ in
            Task { @MainActor in
                guard let self,self.generation==token else {return}
                if self.entries.indices.contains(i+1) {self.play(i+1)}
                else {self.av.seek(to:.zero)}
            }
        }
        observing=item.observe(\.status,options:[.initial,.new]) { [weak self] media,_ in
            let status=media.status
            Task { @MainActor in
                guard let self,self.generation==token else {return}
                if status == .failed {self.fail()}
                else if status == .readyToPlay {
                    self.loading=false
                    if seconds>1 {self.av.seek(to:CMTime(seconds:seconds,preferredTimescale:600))}
                    self.av.play()
                }
            }
        }
        av.replaceCurrentItem(with:item)
    }
    func save() {
        guard !loading,note.isEmpty,av.currentItem?.status == .readyToPlay else {return}
        let position=av.currentTime().seconds
        guard position.isFinite,position>0 else {return}
        offset=position;library.store(Record(film:film,episode:index,seconds:position,site:site,priority:library.sources.preferred))
    }
    func clear() {
        generation+=1;task?.cancel();task=nil
        if let ending {NotificationCenter.default.removeObserver(ending);self.ending=nil}
        observing=nil;av.pause();av.replaceCurrentItem(with:nil)
    }
    func close() {save();clear()}
}
struct Cinema: NSViewRepresentable {
    let av: AVPlayer
    func makeNSView(context:Context) -> AVPlayerView {
        let v=AVPlayerView()
        v.controlsStyle = .floating
        v.showsFullScreenToggleButton=true
        v.player=av
        return v
    }
    func updateNSView(_ nsView:AVPlayerView,context:Context) {}
}
