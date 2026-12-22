package cn.xiaoji.cinema;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;

public final class TvPinyinTest {
    private static TvPinyin engine;
    private static void expect(String input,String word){
        List<TvPinyin.Choice> found=engine.choices(input);
        if(found.isEmpty()||!found.get(0).text.equals(word)||found.get(0).used!=input.length())
            throw new AssertionError(input+" should start with "+word+", found "+(found.isEmpty()?"none":found.get(0).text));
    }
    public static void main(String[] args)throws Exception{
        engine=new TvPinyin(new InputStreamReader(new FileInputStream(args[0]),StandardCharsets.UTF_8));
        engine.title("长安三万里");engine.title("隐秘的角落");
        engine.defaults();
        expect("SHQ","山海情");expect("shanhaiqing","山海情");
        expect("xyj","西游记");expect("LLDQ","流浪地球");expect("NZ","哪吒");
        expect("CASWL","长安三万里");expect("ymdjl","隐秘的角落");
        expect("shan","山");expect("hai","海");expect("qing","情");expect("nv","女");
        expect("lv","旅");expect("zhenhuanzhuan","甄嬛传");
        if(!engine.choices("").isEmpty()||!engine.choices("zzzzz").isEmpty())throw new AssertionError();
        List<TvPinyin.Choice> combo=engine.choices("shanshui");
        if(combo.get(0).used!=4||!combo.get(0).text.equals("山"))throw new AssertionError();
        int chars=0;
        try(BufferedReader input=new BufferedReader(new InputStreamReader(new FileInputStream(args[0]),StandardCharsets.UTF_8))){
            String l;
            while((l=input.readLine())!=null){
                String[] parts=l.split(" ");
                HashSet<String> seen=new HashSet<>();
                for(TvPinyin.Choice c:engine.choices(parts[0]))if(c.used==parts[0].length())seen.add(c.text);
                for(char c:parts[1].toCharArray()){
                    if(!seen.contains(String.valueOf(c)))throw new AssertionError(parts[0]+" can't select "+c);
                    chars++;
                }
            }
        }
        System.out.println("OK, "+chars+" characters, title initials, pinyin and multi-syllable selection.");
    }
}
