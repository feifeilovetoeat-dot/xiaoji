import Foundation

struct Episode {
    let title: String
    let url: URL
}
struct Film: Codable, Identifiable {
    let title, year, kind, region, poster, code: String
    let site: Int
    var id: String { title + "|" + year }
    var matchingYear:String {year.replacingOccurrences(of:"^([0-9]{4})\\s*[-–—]$",with:"$1",options:.regularExpression)}
    var matchID:String {title+"|"+matchingYear}
    init?(_ obj: [String:Any], site: Int) {
        func value(_ field: String) -> String {
            if let str = obj[field] as? String { return str.trimmingCharacters(in: .whitespacesAndNewlines) }
            return (obj[field] as? NSNumber)?.stringValue ?? ""
        }
        title = value("vod_name"); year = value("vod_year"); kind = value("type_name")
        region = value("vod_area"); poster = value("vod_pic"); code = value("vod_id")
        self.site = site
        if title.isEmpty || code.isEmpty || kind.contains("伦理") || kind.contains("成人") || kind.contains("里番") || kind.contains("擦边") { return nil }
    }
    var meta: String { [year,region,kind].filter { !$0.isEmpty }.joined(separator:"   ·   ") }
    var image: URL? { poster.hasPrefix("https://") ? URL(string:poster) : nil }
}
struct Listing {
    let film: Film
    let episodes: [Episode]
    init?(_ obj: [String:Any], site: Int) {
        guard let movie = Film(obj,site:site) else { return nil }
        film = movie
        var playable = [Episode]()
        for group in (obj["vod_play_url"] as? String ?? "").components(separatedBy:"$$$") {
            for segment in group.components(separatedBy:"#") {
                let parts = segment.components(separatedBy:"$")
                guard let u = URL(string:(parts.last ?? "").trimmingCharacters(in:.whitespacesAndNewlines)),
                      u.scheme == "https", ["mp4","m3u8"].contains(u.pathExtension.lowercased()) else { continue }
                playable.append(Episode(title: parts.count > 1 ? parts[0] : "正片",url:u))
            }
            if !playable.isEmpty { break }
        }
        episodes = playable
    }
}
enum Catalog {
    static func json(_ name: String) -> Data {
        guard let u = Bundle.main.url(forResource:name,withExtension:"json") else { return Data() }
        return (try? Data(contentsOf:u)) ?? Data()
    }
    static let sites:[Site] = {
        struct Seed:Decodable {let id:Int;let name:String;let api:URL;let categories:[String:Int]}
        let entries=(try? JSONDecoder().decode([String:[Seed]].self,from:json("sources")))?["sites"] ?? []
        let genres=["sciFi","comedy","action","series","animation"]
        return entries.map { s in Site(id:s.id,name:s.name,api:s.api,categories:[0]+genres.map{s.categories[$0] ?? 0}) }
    }()
    static let picks: [Film] = {
        let all = (try? JSONSerialization.jsonObject(with:json("featured")) as? [[String:Any]]) ?? []
        return all.filter { $0["source"] as? Int == 0 }.compactMap { Film($0,site:0) }
    }()
    static let genres = ["精选","科幻","喜剧","动作","国产剧","动画","收藏","历史"]
    static func fetch(_ api:URL,_ fields:[String:String]) async throws -> [String:Any] {
        guard var c=URLComponents(url:api,resolvingAgainstBaseURL:false),c.scheme=="https" else {throw URLError(.badURL)}
        let items=fields.sorted{$0.key<$1.key}.map{URLQueryItem(name:$0.key,value:$0.value)}
        var extra=URLComponents()
        extra.queryItems=items
        let query=(extra.percentEncodedQuery ?? "").replacingOccurrences(of:"+",with:"%2B")
        c.percentEncodedQuery=[c.percentEncodedQuery,query].compactMap{$0}.filter{!$0.isEmpty}.joined(separator:"&")
        guard let u=c.url else { throw URLError(.badURL) }
        var req=URLRequest(url:u,cachePolicy:.reloadIgnoringLocalCacheData,timeoutInterval:12)
        req.setValue("XiaojiMac/1.1",forHTTPHeaderField:"User-Agent")
        let (bytes,response)=try await URLSession.shared.data(for:req)
        guard let http=response as? HTTPURLResponse else {throw URLError(.badServerResponse)}
        guard (200..<300).contains(http.statusCode) else {throw SourceError("接口返回 HTTP \(http.statusCode)，请检查地址和访问权限。")}
        guard bytes.count<10_000_000,let doc=try? JSONSerialization.jsonObject(with:bytes) as? [String:Any],
              doc["list"] is [[String:Any]] else {throw SourceError("接口未返回苹果 CMS 的 JSON 数据，请确认粘贴的是点播 API 地址。")}
        return doc
    }
    static func query(_ site:Site,_ fields:[String:String]) async throws -> [Listing] {
        var params=fields
        params["ac"]="detail"
        let root=try await fetch(site.api,params)
        return (root["list"] as? [[String:Any]] ?? []).compactMap{Listing($0,site:site.id)}
    }
    static func lookup(_ movie: Film, _ site: Site) async -> Listing? {
        let same = site.id == movie.site
        let rows = try? await query(site,same ? ["ids":movie.code] : ["wd":movie.title])
        return rows?.first { item in
            guard !item.episodes.isEmpty && item.film.title == movie.title else { return false }
            if same { return item.film.code == movie.code }
            return item.film.year.isEmpty || movie.year.isEmpty || item.film.matchingYear == movie.matchingYear
        }
    }
}
