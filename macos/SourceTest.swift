import AVKit
@main struct SourceTest {
    @MainActor static func main() async throws {
        let key="cn.xiaoji.source-tests."+UUID().uuidString
        let prefs=UserDefaults(suiteName:key)!
        defer {prefs.removePersistentDomain(forName:key)}
        let lib=Library(prefs)
        for url in ["file:///test","https://","ftp://example.com","http://example.com","https://example.com/v.m3u8","https://example.com/api.json","https://demo:pass@a.b/"] {
            precondition((try? SourceInput.parse(url)) == nil)
        }
        let imported=try SourceInput.read(Catalog.json("sources"))
        precondition(imported.count==4)
        precondition(lib.sources.ordered.map{$0.id} == [0,1,1000000,1000001])
        let legacy=try JSONSerialization.data(withJSONObject:[
            "saved":[["id":2,"name":"old","api":"https://www.mdzyapi.com/api.php/provide/vod","categories":[Int]()]],
            "nextID":3,"preferred":2])
        var migrated=try JSONDecoder().decode(SourceList.self,from:legacy)
        migrated.remove(2)
        precondition(migrated.ordered.count==4 && migrated.ordered[0].id==2
            && !migrated.ordered[0].custom && migrated.ordered[0].categories[1]==13)
        print("PASS upgrade and defaults")
        let original=imported[0].api.absoluteString
        let duplicate=try SourceInput.parse(original+"/?ac=list&pg=9")
        do {try lib.sources.add(duplicate,first:true);fatalError("duplicate")} catch is SourceError {}
        let sanitized=try SourceInput.parse(original+"?token=ab%2Bcd%3D%3D&pg=9&ac=list")
        precondition(sanitized.api.absoluteString==original+"?token=ab%2Bcd%3D%3D")
        // Run against the same service with a separate JSON configuration, never change app preferences.
        let input=try SourceInput.parse(original+"?format=json&ac=list&pg=1","测试片源")
        let (result,media)=try await SourceInput.probe(input)
        print("mapped",result.categories,"media",media)
        try lib.sources.add(result,first:true)
        let restored=Library(prefs)
        let new=restored.sources.ordered[0]
        precondition(new.id==2 && new.name=="测试片源" && new.categories[1]>0)
        let genre=try await Catalog.query(new,new.filter(1,search:"",page:1)!)
        print("category",genre.count)
        let hits=try await Catalog.query(new,new.filter(0,search:"山海情",page:1)!)
        guard let first=hits.first?.film,first.site==new.id else {exit(3)}
        let p=Playback(first,restored)
        p.av.isMuted=true
        p.start()
        for _ in 0..<72 {
            try await Task.sleep(nanoseconds:350_000_000)
            if p.av.currentTime().seconds>0.4 {break}
        }
        print("playing",p.site,p.entries.count,p.av.currentTime().seconds,p.av.currentItem?.presentationSize ?? .zero)
        guard p.site==new.id,p.av.currentTime().seconds>0.4 else {exit(4)}
        p.close()
        restored.toggle(first)
        restored.sources.remove(new.id)
        let cleaned=Library(prefs)
        precondition(cleaned.sources.ordered.count==4 && cleaned.sources.preferred==0)
        precondition(cleaned.liked(first) && cleaned.record(first) != nil && Playback(first,cleaned).site==0)
        try cleaned.sources.add(result,first:false)
        precondition(cleaned.sources.ordered.last?.id==3)
        cleaned.sources.prioritize(3)
        precondition(Library(prefs).sources.preferred==3)
        for source in Catalog.sites.dropFirst(2) {
            let rows=try await Catalog.query(source,["wd":"山海情"])
            guard let film=rows.first(where:{$0.film.matchID=="山海情|2021"})?.film else {exit(5)}
            let player=Playback(film,cleaned)
            player.av.isMuted=true
            player.connect(source.id)
            for _ in 0..<72 {
                try await Task.sleep(nanoseconds:350_000_000)
                if player.av.currentTime().seconds>0.4 {break}
            }
            print("playing",source.name,player.site,player.entries.count,player.av.currentTime().seconds,player.av.currentItem?.presentationSize ?? .zero)
            guard player.site==source.id,player.av.currentTime().seconds>0.4 else {exit(6)}
            player.close()
        }
        print("PASS")
    }
}
