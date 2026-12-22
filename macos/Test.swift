import AVKit
@main struct QA {
    @MainActor static func main() async throws {
        let key = "cn.xiaoji.qa."+UUID().uuidString
        let prefs=UserDefaults(suiteName:key)!
        defer {prefs.removePersistentDomain(forName:key)}
        let lib=Library(prefs)
        let search=try await Catalog.query(Catalog.sites[0],["wd":"山海情"])
        guard let film=search.first?.film else {exit(1)}
        lib.toggle(film)
        let p=Playback(film,lib)
        p.av.isMuted=true
        p.connect(1,allowBackup:true)
        func waitPlay(_ t: Double) async throws {
            for _ in 0..<120 {
                try await Task.sleep(nanoseconds:300000000)
                if p.av.currentTime().seconds>t {break}
            }
            print("site",p.site,"ep",p.index+1,"sec",p.av.currentTime().seconds,"size",p.av.currentItem?.presentationSize ?? .zero,p.note)
            if !(p.av.currentTime().seconds>t) {exit(2)}
        }
        try await waitPlay(1.5)
        p.play(1,at:30)
        try await waitPlay(30.5)
        p.close()
        let lib2=Library(prefs)
        guard lib2.liked(film),let r=lib2.record(film),r.episode==1,r.seconds>=30 else{exit(3)}
        print("saved",r.seconds)
        for i in 1...5 {
            let hits=try await Catalog.query(Catalog.sites[0],["t":String(Catalog.sites[0].categories[i]),"pg":"1"])
            print(Catalog.genres[i],hits.count,hits.first?.film.kind ?? "")
        }
    }
}
