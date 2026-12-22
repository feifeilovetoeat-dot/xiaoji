import SwiftUI
import AVKit

private let red = Color(red:0.94,green:0.08,blue:0.18)
private let bg = Color(red:0.046,green:0.048,blue:0.062)
private let panel = Color.white.opacity(0.075)
private let cat = NSImage(contentsOf:Bundle.main.url(forResource:"calico",withExtension:"png")!)!
#if !QA
@main struct XiaojiApp: App {
    var body: some Scene {
        Window("小集影视",id:"main") { Home().frame(minWidth:880,minHeight:575) }
            .defaultSize(width:1140,height:736)
    }
}
#endif
struct Action: View {
    let name,icon:String
    var primary=false
    let perform:()->Void
    @State private var over=false
    var body: some View {
        Button(action:perform) {
            Label(name,systemImage:icon).font(.system(size:14,weight:.semibold))
                .padding(.horizontal,18).frame(height:39)
                .background(primary ? red : Color.white.opacity(0.14),in:RoundedRectangle(cornerRadius:9))
                .brightness(over ? 0.11 : 0)
        }.buttonStyle(.plain).onHover {over=$0}
    }
}
struct Cover: View {
    let film:Film
    var body:some View {
        GeometryReader { geo in
            AsyncImage(url:film.image) { phase in
                if let pic=phase.image {
                    pic.resizable().scaledToFill()
                } else {
                    ZStack {
                        LinearGradient(colors:[Color(white:0.18),Color(white:0.08)],startPoint:.topLeading,endPoint:.bottomTrailing)
                        Image(nsImage:cat).resizable().scaledToFit().frame(width:geo.size.width*0.30).opacity(0.45)
                    }
                }
            }.frame(width:geo.size.width,height:geo.size.height).clipped()
        }
    }
}
struct Tile: View {
    let film:Film
    let record:Record?
    let play:()->Void
    @State private var over=false
    var body: some View {
        Button(action:play) {
            VStack(alignment:.leading,spacing:7) {
                Cover(film:film).aspectRatio(0.69,contentMode:.fit)
                    .overlay {
                        if over {
                            ZStack {
                                Color.black.opacity(0.32)
                                Image(systemName:"play.circle.fill").font(.system(size:44))
                            }
                        }
                    }
                    .clipShape(RoundedRectangle(cornerRadius:10))
                    .overlay(RoundedRectangle(cornerRadius:10).stroke(.white.opacity(over ? 0.8 : 0.08),lineWidth:1))
                Text(film.title).font(.system(size:15,weight:.semibold)).lineLimit(1)
                Text(record.map { "续播  ·  第 \($0.episode+1) 集  \(Int($0.seconds)/60):"+String(format:"%02d",Int($0.seconds)%60) } ?? [film.year,film.kind].filter{!$0.isEmpty}.joined(separator:"  ·  "))
                    .font(.system(size:12)).foregroundStyle(.secondary).lineLimit(1)
            }.contentShape(Rectangle())
        }.buttonStyle(.plain).onHover {over=$0}
    }
}
struct Home: View {
    @StateObject var lib=Library()
    @State private var watch:Playback?
    @State private var tab=0
    @State private var text=""
    @State private var term=""
    @State private var hero=1
    @State private var page=1
    @State private var results=[Film]()
    @State private var busy=false
    @State private var manage=false
    @State private var sourceSnapshot=SourceList()
    @State private var searchJob:Task<Void,Never>?
    @State private var message=""
    @State private var request=UUID()
    @FocusState private var searching:Bool
    var title:String { term.isEmpty ? Catalog.genres[tab] : "搜索「"+term+"」" }
    var list:[Film] {
        if !term.isEmpty {return results}
        if tab == 6 {return lib.favorites}
        if tab == 7 {return lib.recent.map(\.film)}
        if tab == 0 {return Catalog.picks}
        return results
    }
    func play(_ f: Film) {searching=false;watch=Playback(f,lib)}
    func select(_ i:Int,_ keyword:String="",_ at:Int=1) {
        searching=false;tab=i;term=keyword;page=at;text=keyword;results=[];message="";busy=false
        let token=UUID()
        searchJob?.cancel();request=token
        guard !term.isEmpty || (1...5).contains(i) else {return}
        busy=true
        let sites=lib.sources.ordered
        searchJob=Task {
            var responded=false
            if keyword.isEmpty {
                for site in sites {
                    guard let params=site.filter(i,search:"",page:at) else {continue}
                    let rows=try? await Catalog.query(site,params)
                    guard request==token,!Task.isCancelled else {return}
                    guard let rows else {continue}
                    responded=true
                    var seen=Set<String>()
                    results=rows.map(\.film).filter{seen.insert($0.matchID).inserted}
                    if !results.isEmpty {break}
                }
            } else {
                await withTaskGroup(of:(Int,[Film]?).self) { group in
                    for site in sites {
                        group.addTask {
                            let rows=try? await Catalog.query(site,["wd":keyword,"pg":String(at)])
                            return (site.id,rows?.map(\.film))
                        }
                    }
                    var bySite=[Int:[Film]]()
                    for await (id,films) in group {
                        guard request==token,!Task.isCancelled else {group.cancelAll();return}
                        guard let films else {continue}
                        responded=true;bySite[id]=films
                        var seen=Set<String>()
                        results=sites.flatMap{bySite[$0.id] ?? []}.filter{seen.insert($0.matchID).inserted}
                    }
                }
            }
            guard request==token,!Task.isCancelled else {return}
            busy=false
            if results.isEmpty {message = responded ? "这一页没有找到影片" : "片源暂时无法连接，请检查网络"}
        }
    }
    var header:some View {
        HStack(spacing:15) {
            Button {select(0)} label:{
                HStack(spacing:8) {
                    Image(nsImage:cat).resizable().scaledToFit().frame(width:37,height:37)
                    Text("小集影视").font(.system(size:21,weight:.bold))
                }
            }.padding(.trailing,8)
            ForEach(Catalog.genres.indices,id:\.self) {i in
                let active = tab == i && term.isEmpty
                Button {select(i)} label:{
                    Text(Catalog.genres[i]).font(.system(size:14,weight:active ? .bold : .medium))
                        .foregroundColor(.white.opacity(active ? 1 : 0.69)).frame(height:38)
                        .overlay(alignment:.bottom){if active {Capsule().fill(red).frame(height:3)}}
                }
            }
            Spacer(minLength:2)
            Button {searching=false;sourceSnapshot=lib.sources;manage=true} label:{
                Label("片源",systemImage:"slider.horizontal.3").font(.system(size:14,weight:.medium))
                    .padding(.horizontal,12).frame(height:34).background(panel,in:Capsule())
            }.help("添加和管理片源").keyboardShortcut(",",modifiers:.command)
            HStack {
                Image(systemName:"magnifyingglass").foregroundColor(.secondary)
                TextField("搜索片名",text:$text).focused($searching).textFieldStyle(.plain)
                    .onSubmit {
                        let q=text.trimmingCharacters(in:.whitespacesAndNewlines)
                        if !q.isEmpty {select(0,q)}
                    }
                if !text.isEmpty {Button {select(0)} label:{Image(systemName:"xmark.circle.fill")}}
            }.padding(.horizontal,12).frame(minWidth:120,idealWidth:180,maxWidth:180).frame(height:34).background(panel,in:Capsule())
        }.buttonStyle(.plain).padding(.horizontal,32).frame(height:73)
    }
    func feature(_ f: Film) -> some View {
        ZStack(alignment:.leading) {
            Cover(film:f).id(f.id)
            LinearGradient(colors:[bg,bg.opacity(0.91),bg.opacity(0.32),bg.opacity(0.12)],startPoint:.leading,endPoint:.trailing)
            LinearGradient(colors:[bg.opacity(0.15),.clear,bg],startPoint:.top,endPoint:.bottom)
            VStack(alignment:.leading,spacing:13) {
                HStack(spacing:9) {
                    Capsule().fill(red).frame(width:4,height:15)
                    Text("小集精选").font(.system(size:13,weight:.bold)).tracking(2)
                    ForEach(Catalog.picks.indices,id:\.self) { i in
                        Button {hero=i} label:{
                            Capsule().fill(i==hero ? red : Color.white.opacity(0.44)).frame(width:i==hero ? 17:6,height:6)
                                .frame(height:22).contentShape(Rectangle())
                        }.buttonStyle(.plain).help(Catalog.picks[i].title)
                    }
                }
                Text(f.title).font(.system(size:46,weight:.heavy))
                Text(f.meta).font(.system(size:15)).foregroundStyle(.white.opacity(0.8))
                HStack(spacing:12) {
                    Action(name:lib.record(f)==nil ? "立即播放":"继续观看",icon:"play.fill",primary:true){play(f)}
                    Action(name:lib.liked(f) ? "已收藏":"收藏",icon:lib.liked(f) ? "checkmark":"plus"){lib.toggle(f)}
                    Button("换一部  ›"){hero=(hero+1)%Catalog.picks.count}.buttonStyle(.plain).padding(.leading,7)
                }.padding(.top,13)
            }.padding(.horizontal,38)
        }.frame(height:280).clipped()
    }
    var content:some View {
        ScrollView {
            VStack(alignment:.leading,spacing:19) {
                if tab==0 && term.isEmpty && Catalog.picks.indices.contains(hero) {feature(Catalog.picks[hero])}
                HStack {
                    Text(tab==0 && term.isEmpty ? "小集片单":title).font(.system(size:21,weight:.bold))
                    if busy {ProgressView().controlSize(.small)}
                    Spacer()
                    if (1...5).contains(tab) || !term.isEmpty {
                        Button("上一页"){select(tab,term,page-1)}.disabled(page==1 || busy)
                        Text("第 \(page) 页").foregroundStyle(.secondary)
                        Button("下一页"){select(tab,term,page+1)}.disabled(busy || results.isEmpty)
                    }
                }.padding(.horizontal,34).padding(.top,6)
                if list.isEmpty && !busy {
                    VStack(spacing:16) {
                        Image(nsImage:cat).resizable().scaledToFit().frame(width:76,height:76)
                        Text(message.isEmpty ? (tab==6 ? "收藏喜欢的影片后，就能在这里找到它们":"看过的影片会出现在这里") : message)
                        Button(message.isEmpty ? "去看精选":"重新加载"){select(tab,term,page)}
                    }.foregroundStyle(.secondary).frame(maxWidth:.infinity).padding(.top,80)
                }
                LazyVGrid(columns:[GridItem(.adaptive(minimum:148,maximum:238),spacing:18)],alignment:.leading,spacing:24) {
                    ForEach(list) {f in
                        Tile(film:f,record:lib.record(f)){play(f)}.contextMenu {
                            Button(lib.liked(f) ? "取消收藏":"加入收藏"){lib.toggle(f)}
                        }
                    }
                }.padding(.horizontal,34)
            }.padding(.bottom,36)
        }.id(request)
    }
    var body:some View {
        ZStack {
            bg.ignoresSafeArea()
            VStack(spacing:0){header;content}.opacity(watch==nil ? 1:0).disabled(watch != nil)
            if let watch {Theater(p:watch,lib:lib){ self.watch=nil }}
        }.preferredColorScheme(.dark).tint(red)
            .sheet(isPresented:$manage,onDismiss:{
                if sourceSnapshot != lib.sources && (!term.isEmpty || (1...5).contains(tab)) {select(tab,term,1)}
            }) { Manage(lib:lib) }
    }
}
struct Theater: View {
    @ObservedObject var p:Playback
    @ObservedObject var lib:Library
    let dismiss:()->Void
    private let tick=Timer.publish(every:5,on:.main,in:.common).autoconnect()
    var body:some View {
        VStack(spacing:0) {
            HStack(spacing:18) {
                Action(name:"返回",icon:"chevron.left"){dismiss()}.keyboardShortcut(.escape,modifiers:[])
                Text(p.film.title).font(.title2.bold()).lineLimit(1)
                if p.entries.indices.contains(p.index){Text(p.entries[p.index].title).foregroundStyle(.secondary)}
                Spacer()
                Action(name:lib.liked(p.film) ? "已收藏":"收藏",icon:lib.liked(p.film) ? "checkmark":"plus") {lib.toggle(p.film)}
            }.padding(.horizontal,25).frame(height:74)
            HStack(spacing:0) {
                ZStack {
                    Color.black
                    Cinema(av:p.av)
                    if p.loading {VStack {ProgressView();Text("正在连接片源…")}}
                    if !p.note.isEmpty {VStack(spacing:18){
                        Text(p.note)
                        Action(name:"重试",icon:"arrow.clockwise",primary:true){p.connect(p.site,allowBackup:true)}
                    }}
                }
                VStack(alignment:.leading,spacing:16) {
                    Text("播放来源").font(.headline)
                    Menu {
                        ForEach(lib.sources.ordered){ source in
                            Button {p.connect(source.id)} label:{
                                if p.site==source.id { Label(source.name,systemImage:"checkmark") }
                                else { Text(source.name) }
                            }
                        }
                    } label:{
                        Text(lib.sources.site(p.site)?.name ?? "选择片源").lineLimit(1).frame(maxWidth:.infinity,alignment:.leading)
                    }.menuStyle(.borderlessButton).padding(10).background(panel,in:RoundedRectangle(cornerRadius:7))
                    Divider()
                    HStack {
                        Text("选集").font(.headline)
                        Spacer()
                        if p.entries.count>1 {Text("共 \(p.entries.count) 集").foregroundStyle(.secondary)}
                    }
                    ScrollViewReader {reader in
                        ScrollView {
                            LazyVGrid(columns:[GridItem(.adaptive(minimum:85))],spacing:9) {
                                ForEach(p.entries.indices,id:\.self){ i in
                                    Button {p.play(i)} label:{
                                        Text(p.entries[i].title).lineLimit(1).frame(maxWidth:.infinity).frame(height:38)
                                            .background(p.index==i ? red:panel,in:RoundedRectangle(cornerRadius:7))
                                    }.id(i)
                                }
                            }
                        }.onChange(of:p.entries.count){_ in reader.scrollTo(p.index,anchor:.center)}
                    }
                    if p.index+1<p.entries.count {Action(name:"下一集",icon:"forward.end.fill"){p.play(p.index+1)}}
                }.buttonStyle(.plain).padding(18).frame(width:247)
            }
        }.background(bg).onAppear{p.start()}.onDisappear{p.close()}
            .onReceive(tick){_ in p.save()}
            .onReceive(NotificationCenter.default.publisher(for:NSApplication.willTerminateNotification)){_ in p.save()}
    }
}
