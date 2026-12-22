import Foundation

struct Site: Codable,Identifiable,Equatable {
    let id:Int
    var name:String
    let api:URL
    let categories:[Int]
    var custom:Bool {!Catalog.sites.contains{$0.key==key}}
    var host:String {api.host ?? name}
    var key:String {
        var c=URLComponents(url:api,resolvingAgainstBaseURL:false)!
        c.host=host.lowercased()
        if c.port==443 { c.port=nil }
        while c.path.hasSuffix("/") { c.percentEncodedPath=String(c.percentEncodedPath.dropLast()) }
        return c.string ?? api.absoluteString
    }
    func filter(_ genre:Int,search:String,page:Int) -> [String:String]? {
        if !search.isEmpty {return ["wd":search,"pg":String(page)]}
        guard categories.indices.contains(genre),categories[genre]>0 else {return nil}
        return ["t":String(categories[genre]),"pg":String(page)]
    }
}

struct SourceList: Codable,Equatable {
    private(set) var saved=[Site]()
    private(set) var preferred=0
    private var nextID=2
    var ordered:[Site] {
        // Existing preferences and playback records use the original ID of an imported URL.
        let defaults=Catalog.sites.map { site -> Site in
            guard let prior=saved.first(where:{$0.key==site.key}) else {return site}
            return Site(id:prior.id,name:site.name,api:site.api,categories:site.categories)
        }
        let all=defaults+saved.filter{$0.custom}
        return all.filter{$0.id==preferred}+all.filter{$0.id != preferred}
    }
    func site(_ id:Int) -> Site? {ordered.first{$0.id==id}}
    func validate(_ s:Site) throws {
        if let old=ordered.first(where:{$0.key==s.key}) {
            throw SourceError("这个接口已在列表中，名称为「\(old.name)」。")
        }
    }
    mutating func add(_ candidate:Site,first:Bool) throws {
        try validate(candidate)
        while site(nextID) != nil || Catalog.sites.contains(where:{$0.id==nextID}) {nextID+=1}
        let new=Site(id:nextID,name:candidate.name,api:candidate.api,categories:candidate.categories)
        saved.append(new)
        if first {preferred=nextID}
        nextID+=1
    }
    mutating func prioritize(_ id:Int) {
        if site(id) != nil {preferred=id}
    }
    mutating func remove(_ id:Int) {
        guard site(id)?.custom==true else {return}
        saved.removeAll{$0.id==id}
        if preferred==id {preferred=0}
    }
}

struct SourceError: LocalizedError {
    let message:String
    init(_ msg:String){message=msg}
    var errorDescription:String? {message}
}

enum SourceInput {
    static let selectors=["ac","pg","wd","t","ids","h","page"]
    static func parse(_ address:String,_ name:String="") throws -> Site {
        let text=address.trimmingCharacters(in:.whitespacesAndNewlines)
        guard var c=URLComponents(string:text),c.scheme?.lowercased()=="https",
            let host=c.host,!host.isEmpty,c.user==nil,c.password==nil,c.fragment==nil,
            !text.contains(where:{$0.isWhitespace}),!text.contains("\\"),
            !["json","m3u","m3u8","mp4","jar"].contains(c.url?.pathExtension.lowercased() ?? "") else {
                throw SourceError("请填写 HTTPS 苹果 CMS 点播接口。配置文件请点「导入 JSON」，不支持直播列表或视频直链。")
            }
        c.scheme="https"
        let keep=c.percentEncodedQueryItems?.filter{!selectors.contains($0.name.removingPercentEncoding?.lowercased() ?? "")}
        c.percentEncodedQueryItems=keep?.isEmpty==true ? nil : keep
        guard let url=c.url else {throw SourceError("请检查接口地址。")}
        let label=name.trimmingCharacters(in:.whitespacesAndNewlines)
        return Site(id:-1,name:label.isEmpty ? host : String(label.prefix(50)),api:url,categories:[])
    }
    static func read(_ data:Data) throws -> [Site] {
        guard data.count<=2_000_000 else {throw SourceError("请使用 2 MB 以内的 JSON 文件。")}
        guard let root=try? JSONSerialization.jsonObject(with:data) else {throw SourceError("无法读取 JSON 文件。")}
        let doc=root as? [String:Any]
        var rows=(doc?["sites"] as? [[String:Any]]) ?? (root as? [[String:Any]]) ?? []
        if let dict=doc?["api_site"] as? [String:[String:Any]] {rows+=dict.keys.sorted().compactMap{dict[$0]}}
        if let doc,doc["api"] != nil {rows.append(doc)}
        var seen=Set<String>()
        let sites=rows.compactMap { row -> Site? in
            guard let api=row["api"] as? String,
                  let s=try? parse(api,row["name"] as? String ?? ""),seen.insert(s.key).inserted else {return nil}
            return s
        }
        if sites.isEmpty {throw SourceError("未找到 HTTPS 接口。请选择包含 sites 或 api_site 的点播配置文件。")}
        return sites
    }
    static func probe(_ candidate:Site) async throws -> (Site,Bool) {
        let root=try await Catalog.fetch(candidate.api,["ac":"list","pg":"1"])
        guard let list=root["list"] as? [[String:Any]],let sample=list.compactMap({Film($0,site:-1)}).first else {
            throw SourceError("没有识别到苹果 CMS 影片列表，请检查接口地址。")
        }
        let detail=try await Catalog.fetch(candidate.api,["ac":"detail","ids":sample.code])
        guard let rows=detail["list"] as? [[String:Any]],
              let row=rows.first(where:{Film($0,site:-1)?.code==sample.code && $0["vod_play_url"] is String}),
              let item=Listing(row,site:-1) else {throw SourceError("详情接口未返回可识别的点播数据。")}
        let types=root["class"] as? [[String:Any]] ?? []
        let aliases=[["科幻片","科幻","科幻电影"],["喜剧片","喜剧","喜剧电影"],["动作片","动作","动作电影"],
                     ["国产剧","陆剧","大陆剧","内地剧","国产连续剧"],["动画片","动画电影","动画","动漫电影","国产动漫"]]
        var categories=[0]
        for names in aliases {
            var matched=0
            for name in names {
                if let t=types.first(where:{ ($0["type_name"] as? String)?.trimmingCharacters(in:.whitespacesAndNewlines)==name }),
                   let value=t["type_id"],let id=Int(String(describing:value)),id>0 {matched=id;break}
            }
            categories.append(matched)
        }
        let result=Site(id:candidate.id,name:candidate.name,api:candidate.api,categories:categories)
        return (result,!item.episodes.isEmpty)
    }
}
