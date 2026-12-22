package cn.xiaoji.cinema;

import java.io.*;
import java.util.*;

/** Small, offline syllable index. Candidate lengths count letters, not displayed characters. */
final class TvPinyin {
    static final class Choice {
        final String text;
        final int used;
        Choice(String text,int used){this.text=text;this.used=used;}
    }
    private final Map<String,String> chars=new TreeMap<>();
    private final Map<Character,String> readings=new HashMap<>();
    private final Map<String,String[]> titles=new LinkedHashMap<>();

    TvPinyin(Reader table) throws IOException {
        try(BufferedReader in=new BufferedReader(table)){
            String row;
            while((row=in.readLine())!=null){
                int space=row.indexOf(' ');
                if(space<=0)continue;
                String py=row.substring(0,space),letters=row.substring(space+1);
                chars.put(py,letters);
                for(char c:letters.toCharArray())readings.put(c,py);
            }
        }
        for(String pair:new String[]{"ti体题提替","chang长","zhang张","zhong重","chong重","zhuan传","hang行",
                "le乐","yue乐","ne哪","hai海","de的","di地","du都","shen神",
                "lv旅绿吕","nv女","wan万","qing情庆青清晴","zhen真镇珍甄","ren人任","huan环欢幻还嬛",
                "qi奇七气起骑期器妻","zha吒炸","jue觉绝决角","zhao赵找照朝","chao超朝潮","zhai宅寨",
                "xi西喜系希戏吸袭","xian仙现先线险","lie猎烈列","dou斗都","sha杀沙","jin金进今禁尽近",
                "mo魔末莫墨默","fu复福父夫副富服府","yu雨宇与余鱼玉欲遇预狱域","wang王往网望亡忘",
                "yi一以意义异忆医衣遗艺役伊","xue雪学血","xie谢邪血","huo火活或货","lu路陆录鹿鲁露",
                "xiao小笑消校肖","xuan悬选玄轩","dao道岛盗刀到","zhui追坠","feng风封峰凤疯锋",
                "hua花华化画话","ta他她塔它","kong空恐控","an安暗案","bao宝暴报保爆堡","xing星行性形醒刑",
                "shi是时世十师事市使士石式史尸视失狮诗食","wei为卫未唯危微尾维威魏","li里力李离理利历丽礼黎",
                "jiang江将姜降","ji机极记集际季计纪迹击吉激基急级","shui水谁","shei谁","zheng正证争征郑",
                "dian电点店殿典","zhan战站展斩","qiang枪强墙","tian天田甜","gui鬼归贵轨诡","zhe者这折",
                "quan全拳权犬圈","chuan传川穿船","nan南男难","san三散伞","ai爱哀艾","jiu九久救酒旧就","zu族组祖足",
                "zui最罪醉","yun云运韵","ming名明命鸣","dong东动冬洞董","yuan源远原缘院愿园圆怨",
                "fei飞非费废妃","han汉韩寒汗","wu无武五舞物雾吴屋午","xin心新信辛","shu书树数术蜀鼠",
                "gu古故谷孤骨顾","hu湖虎护互胡狐户","la拉辣啦","ke可科克客刻柯","ye夜也叶野业爷",
                "ge歌个哥格阁"}) {
            int n=0;while(n<pair.length()&&pair.charAt(n)>='a'&&pair.charAt(n)<='z')n++;
            String py=pair.substring(0,n);
            StringBuilder merged=new StringBuilder();
            for(char c:(pair.substring(n)+chars.getOrDefault(py,"")).toCharArray())
                if(merged.indexOf(String.valueOf(c))<0)merged.append(c);
            chars.put(py,merged.toString());
        }
    }
    void title(String name){
        if(name==null||name.isEmpty()||name.length()>36||titles.containsKey(name))return;
        StringBuilder full=new StringBuilder(),abbr=new StringBuilder();
        for(char c:name.toLowerCase(Locale.ROOT).toCharArray()){
            String py=readings.get(c);
            if(py==null&&((c>='a'&&c<='z')||Character.isDigit(c)))py=String.valueOf(c);
            if(py==null)continue;
            full.append(py);abbr.append(py.charAt(0));
        }
        if(abbr.length()>1)titles.put(name,new String[]{full.toString(),abbr.toString()});
    }
    void defaults(){
        for(String name:("山海情 三体 流浪地球 流浪地球2 西游记 长安三万里 哪吒 哪吒之魔童闹海 飞驰人生 飞驰人生2 "+
                "甄嬛传 庆余年 狂飙 繁花 红楼梦 三国演义 水浒传 大闹天宫 新白娘子传奇 琅琊榜 唐朝诡事录 "+
                "名侦探柯南 哆啦A梦 海贼王 火影忍者 凡人修仙传 斗破苍穹 斗罗大陆 熊出没 汪汪队立大功 小猪佩奇 "+
                "阿凡达 疯狂动物城 冰雪奇缘 星际穿越 哈利波特 复仇者联盟 指环王 速度与激情 变形金刚 "+
                "电影 电视 电视剧 影视 片源 资源 动作 喜剧 爱情 动画 动漫 科幻 冒险 警察 侦探 "+
                "你好 我们 你们 我的 你的 故事 世界 中国 人生 时间 少年 大海 天空 黑夜 黑暗 英雄 游戏 "+
                "城市 家庭 小集 测试 北京 上海 香港 台湾 美国 英国 日本 韩国 春天 夏天 秋天 冬天").split(" "))title(name);
        titles.put("水浒传",new String[]{"shuihuzhuan","shz"});
        titles.put("长安三万里",new String[]{"changansanwanli","caswl"});
        titles.put("甄嬛传",new String[]{"zhenhuanzhuan","zhz"});
        titles.put("哪吒",new String[]{"nezha","nz"});
        titles.put("哪吒之魔童闹海",new String[]{"nezhazhimotongnaohai","nzzmtnh"});
    }
    List<Choice> choices(String raw){
        String key=raw.toLowerCase(Locale.ROOT);
        List<Choice> out=new ArrayList<>();
        if(key.isEmpty())return out;
        List<Choice> partial=new ArrayList<>();
        if(key.length()>1){
            for(Map.Entry<String,String[]> t:titles.entrySet()){
                String[] names=t.getValue();
                if(names[0].equals(key)||names[1].equals(key))out.add(new Choice(t.getKey(),key.length()));
                else if(names[0].startsWith(key)||names[1].startsWith(key))partial.add(new Choice(t.getKey(),key.length()));
            }
        }
        // Prefer a complete first syllable and retain the rest for the next selection.
        String exact=null;
        for(int n=Math.min(6,key.length());n>=1;n--){
            String py=key.substring(0,n);
            if(chars.containsKey(py)){exact=py;break;}
        }
        if(exact!=null){
            String group=chars.get(exact);
            int i=0;
            for(char c:group.toCharArray()){
                if(i++==2)out.addAll(partial.subList(0,Math.min(3,partial.size())));
                out.add(new Choice(String.valueOf(c),exact.length()));
            }
            if(i<=2)out.addAll(partial);
        } else {
            out.addAll(partial);
            for(Map.Entry<String,String> e:chars.entrySet())if(e.getKey().startsWith(key))
                out.add(new Choice(e.getValue().substring(0,1),key.length()));
        }
        return out;
    }
}
