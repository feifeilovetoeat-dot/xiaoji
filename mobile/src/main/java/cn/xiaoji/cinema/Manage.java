package cn.xiaoji.cinema;

import android.content.*;
import android.os.Bundle;
import android.view.*;
import android.widget.*;
import android.text.InputType;
import org.json.*;
import java.util.*;
import static cn.xiaoji.cinema.Library.*;

public class Manage extends Screen {
    int token;
    LinearLayout body;
    EditText name,url;
    TextView status,save;
    @Override protected void onCreate(Bundle b){
        super.onCreate(b);
        ScrollView list=new ScrollView(this);body=col();add(list,body,W,H);add(root,list,W,W);
        render();
    }
    EditText field(String hint){
        EditText v=new EditText(this);v.setTextSize(15);v.setSingleLine();
        v.setHint(hint);v.setTextColor(W);v.setHintTextColor(MUTE);v.setBackground(rounded(PANEL,12));
        v.setInputType(InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        pad(v,12,0);add(body,v,W,48);gap(body,10);return v;
    }
    void render(){
        token++;body.removeAllViews();pad(body,17,10);
        LinearLayout header=row();add(header,icon(5,W,23,"返回",this::back),36,45);
        flex(header,text("管理片源",23,W,true),52);add(body,header,W,H);
        gap(body,10);
        name=field("片源名称（可选）");url=field("https://…/api.php/provide/vod");
        url.setInputType(InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_VARIATION_URI|InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        url.setAutofillHints((String[])null);
        LinearLayout actions=row();
        flex(actions,button("测试连接",DIM,W,()->test(false)),46);gap(actions,9);
        save=button("添加并优先",0xfff5f6f8,0xff101114,()->test(true));flex(actions,save,46);add(body,actions,W,H);
        status=text("",14,MUTE,false);status.setPadding(0,dp(9),0,dp(9));add(body,status,W,H);
        add(body,button("从本地 JSON 选择片源",0,RED,()->{
            Intent intent=new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("*/*");
            try{startActivityForResult(intent,8);}catch(ActivityNotFoundException e){toast("设备没有文件选择器");}
        }),W,44);
        gap(body,12);add(body,text("支持苹果 CMS 的 HTTPS JSON 接口，可粘贴单个地址或导入配置后逐个选择。搜索词会发给列表内的片源，请只添加信任的服务。",13,MUTE,false),W,H);
        gap(body,18);add(body,text("当前片源",19,W,true),W,42);
        for(int id:Sources.order()){
            Sources.Site site=Sources.all.get(id);
            LinearLayout item=col();pad(item,2,3);
            LinearLayout row=row();flex(row,single(site.name,16,W,true),38);
            boolean first=Sources.first()==id;
            add(row,button(first?"优先":"设为优先",0,first?RED:MUTE,()->{pref.edit().putInt("first",id).apply();render();}),H,34);
            if(!Sources.builtIn(id))add(row,button("删除",0,RED,()->confirm("删除片源",
                "要从这台手机移除「"+site.name+"」吗？之后可通过原地址重新添加。","删除",true,
                ()->{Sources.remove(id);render();})),H,36);
            add(item,row,W,H);
            TextView address=single((Sources.builtIn(id)?"内置  ·  ":"自定义  ·  ")+android.net.Uri.parse(site.api).getHost(),13,MUTE,false);
            add(item,address,W,30);
            click(address,()->{name.setText(site.name);url.setText(site.api);body.getParent().requestChildFocus(body,name);name.requestFocus();});
            add(body,item,W,H);View divider=new View(this);divider.setBackgroundColor(0x1effffff);body.addView(divider,W,1);
        }
        gap(body,16);
    }
    void test(boolean store){
        final String api=url.getText().toString().trim(),label=name.getText().toString().trim();
        if(api.isEmpty()){status.setTextColor(0xffff8390);status.setText("请粘贴片源接口地址");url.requestFocus();return;}
        if(api.startsWith("{")||api.startsWith("[")){parse(api);return;}
        int job=++token;save.setText(store?"正在添加…":"测试中…");save.setEnabled(false);save.setAlpha(.7f);
        status.setText("正在检查接口和播放地址…");status.setTextColor(MUTE);
        Sources.test(label,api,(site,msg)->{
            if(job!=token||gone())return;
            save.setText("添加并优先");save.setEnabled(true);save.setAlpha(1);
            if(!api.equals(url.getText().toString().trim())||!label.equals(name.getText().toString().trim())){status.setText("输入已变更，请重新测试");return;}
            status.setTextColor(site==null?0xffff8390:0xff62d6a3);status.setText(msg);
            if(!store||site==null)return;
            if(!Sources.addSite(site)){status.setText("列表中已有这个接口，可直接设为优先。");return;}
            getSystemService(android.view.inputmethod.InputMethodManager.class).hideSoftInputFromWindow(url.getWindowToken(),0);
            Motion.tick(save);render();status.setText("已添加「"+site.name+"」，并设为优先片源。");status.setTextColor(0xff62d6a3);
        });
    }
    @Override protected void onActivityResult(int req,int result,Intent data){
        super.onActivityResult(req,result,data);
        if(req!=8||result!=RESULT_OK||data==null||data.getData()==null)return;
        save.setEnabled(true);save.setAlpha(1);save.setText("添加并优先");
        int job=++token;pool.execute(()->{
            try{
                String raw=read(getContentResolver().openInputStream(data.getData()));
                main.post(()->{if(job==token&&!gone())parse(raw);});
            }catch(Exception e){main.post(()->{if(!gone())status.setText("无法读取配置文件");});}
        });
    }
    void parse(String raw){
        save.setText("添加并优先");save.setEnabled(true);save.setAlpha(1);
        try{
            Object value=new JSONTokener(raw).nextValue();
            JSONArray list=value instanceof JSONArray?(JSONArray)value:((JSONObject)value).optJSONArray("sites");
            if(list==null)list=new JSONArray().put(value);
            ArrayList<String> labels=new ArrayList<>(),links=new ArrayList<>();
            for(int i=0;i<list.length();i++){
                JSONObject item=list.optJSONObject(i);if(item==null||item.optInt("type",1)!=1)continue;
                String link=item.optString("api",item.optString("url"));
                if(!link.startsWith("https://"))continue;
                labels.add(item.optString("name",android.net.Uri.parse(link).getHost()));links.add(link);
            }
            if(links.isEmpty())throw new JSONException("no sites");
            Pane chooser=new Pane("导入片源");
            chooser.note("选择一个接口填入表单，核对地址后再添加。");
            for(int i=0;i<links.size();i++){
                int index=i;
                chooser.entry(16,labels.get(i),android.net.Uri.parse(links.get(i)).getHost(),false,true,()->{
                    chooser.dismiss();name.setText(labels.get(index));url.setText(links.get(index));
                    status.setTextColor(MUTE);status.setText("请核对地址后点「添加并优先」");
                });
            }
            chooser.open();
        } catch(Exception e){status.setText("配置里没有可用的 HTTPS 点播接口");}
    }
}
