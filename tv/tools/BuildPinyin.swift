// Rebuild with swift tv/tools/BuildPinyin.swift > tv/src/main/assets/tv-pinyin.txt
// Prefer frequent characters, the GB2312 level-one repertoire, then other unified ideographs.
import Foundation
let frequent = """
的一是了我不在人有他这为之来个中上大国地到以说时要就出会可也你对生能而子那得于着下自年过发后作里用道行所然家种事成方多经去法学如都同现当没动面起看天定分还进好小部其些主样理心她本前开但因只从想实日军者意无力它与长把机十民第公此已工使情明性知全三又关点正外高间将两次文等水新光山海风西城爱神龙影夜王梦战世界空名电金星红花英雄传奇火白黑猫飞流浪球安万里侠冒险喜剧动漫魔童哪吒游记春夏秋冬月雨雪少年时间片未极秘警察家族超人间谍任务速度激情斗罗陆斗破苍穹凡修仙狐妖怪兽蜘蛛航贼火忍柯南侦探珠宝怒死命运转杀手笑悲伤故事笑话疯年华美丽平凡悬疑迷雾剧场唐朝诡案庆余甄嬛传扫毒罚罪热辣滚烫狂飙繁花惊悚恐怖异形大圣归来星际穿越楚门漫威复仇者联盟加勒比盗围追逃亡阿凡达八佰爵士队长奥特曼雪奇缘归途勇敢爸妈姐妹儿女课堂百千万亿二四五六七八九零
"""
var buckets=[String:String]()
var seen=Set<Character>()
let gb=String.Encoding(rawValue:CFStringConvertEncodingToNSStringEncoding(CFStringEncoding(CFStringEncodings.GB_18030_2000.rawValue)))
var chars=Array(frequent)
for high in 0xb0...0xd7 {
    for low in 0xa1...0xfe {
        if let text=String(bytes:[UInt8(high),UInt8(low)],encoding:gb),let c=text.first{chars.append(c)}
    }
}
for value in 0x4e00...0x9fff {chars.append(Character(UnicodeScalar(value)!))}
for ch in chars where seen.insert(ch).inserted {
    guard let latin=String(ch).applyingTransform(.mandarinToLatin,reverse:false) else {continue}
    let py=latin.lowercased().replacingOccurrences(of:"ü",with:"v",options:.literal).decomposedStringWithCanonicalMapping
        .replacingOccurrences(of:"u\u{308}",with:"v",options:.literal)
        .folding(options:.diacriticInsensitive,locale:Locale(identifier:"en_US_POSIX"))
    if !py.isEmpty && py.allSatisfy({$0.isASCII && $0.isLetter}) {buckets[py,default:""].append(ch)}
}
for key in buckets.keys.sorted() {print(key+" "+buckets[key]!)}
