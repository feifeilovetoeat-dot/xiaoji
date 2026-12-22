package cn.xiaoji.cinema;

import android.app.Dialog;
import android.graphics.drawable.ColorDrawable;
import android.view.*;
import android.view.inputmethod.InputMethodManager;
import android.widget.*;
import java.io.*;
import java.util.*;

import static cn.xiaoji.cinema.Screen.*;
import static android.view.KeyEvent.*;

/** All views in this dialog are remote controls. No installed IME is required. */
final class TvKeyboard {
    static final int PINYIN=0,LOWER=1,UPPER=2,SYMBOLS=3;
    static final int KEY=0xff323239, LIGHT=0xff45454e, PINK=0xffff6a7a;
    static final String[] ABC={"qwertyuiop","asdfghjkl-","zxcvbnm./_","1234567890"};
    static final String[] MARK={":/?&=%#@._","-+~!$*'(),","[]{}<>;|\\\"","1234567890"};
    static final int PAGE=6;
    private final Screen host;
    private final EditText target;
    private final Runnable submit;
    private final boolean uri;
    private final Dialog dialog;
    private final LinearLayout sheet;
    private final TextView[] modes=new TextView[4],keys=new TextView[40],options=new TextView[PAGE];
    private final TvPinyin engine;
    private TextView preview,composition,previous,next,hint;
    private String value,raw="";
    private int mode,offset;
    private List<TvPinyin.Choice> choices=Collections.emptyList();

    TvKeyboard(Screen host,EditText field,boolean uri,Runnable submit){
        this.host=host;this.target=field;this.uri=uri;this.submit=submit;
        value=field.getText().toString();mode=uri?LOWER:PINYIN;
        engine=host.dictionary();
        dialog=new Dialog(host,android.R.style.Theme_Material_NoActionBar_Fullscreen);
        Window w=dialog.getWindow();
        w.setBackgroundDrawable(new ColorDrawable(0xb8000000));
        w.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_HIDDEN);
        w.addFlags(WindowManager.LayoutParams.FLAG_ALT_FOCUSABLE_IM);
        w.getDecorView().setSystemUiVisibility(5894);
        FrameLayout outer=new FrameLayout(host);
        sheet=host.col();host.pad(sheet,26,21);sheet.setBackground(host.rounded(0xff17171d,20));
        host.layer(outer,sheet,928,H,Gravity.CENTER,0,0);
        dialog.setContentView(outer);
        w.setLayout(W,W);
        build();
        dialog.setOnKeyListener((d,k,event)->dispatch(k,event));
        dialog.setOnCancelListener(d->writeBack());
    }

    void show(){
        host.getSystemService(InputMethodManager.class).hideSoftInputFromWindow(target.getWindowToken(),0);
        dialog.show();keys[0].requestFocus();
    }
    private void writeBack(){
        target.setText(value);target.setSelection(value.length());target.requestFocus();
    }
    private void finish(boolean system){
        if(system){
            value+=raw;raw="";
        } else if(!raw.isEmpty()){
            if(!choices.isEmpty()&&choices.get(0).used==raw.length())choose(0);
            else {hint.setText("请先选字，或切到 abc 使用英文字母");return;}
        }
        if(!system&&submit!=null&&value.trim().isEmpty()){
            hint.setText("请先输入要搜索的片名");return;
        }
        dialog.dismiss();writeBack();
        if(system){
            target.post(()->{
                if(host.gone()||!target.isAttachedToWindow())return;
                target.setShowSoftInputOnFocus(true);
                boolean accepted=host.getSystemService(InputMethodManager.class).showSoftInput(target,0);
                if(!accepted){
                    target.setShowSoftInputOnFocus(false);
                    host.toast("系统键盘未打开，按确认键使用小集键盘");
                }
            });
        }else if(submit!=null)submit.run();
    }
    private LinearLayout line(int height){
        LinearLayout box=host.row();host.add(sheet,box,W,height);return box;
    }
    private TextView key(LinearLayout parent,String label,int width,int h,int font,Runnable action){
        if(parent.getChildCount()>0)host.gap(parent,8);
        TextView b=host.button(label,KEY,W,action);
        b.setTextSize(0,host.dp(font));host.pad(b,3,0);
        b.setId(View.generateViewId());
        if(width==0)host.flex(parent,b,h);else host.add(parent,b,width,h);
        return b;
    }
    private void build(){
        LinearLayout top=line(42);
        host.add(top,host.cat(),36,36);host.gap(top,10);
        host.flex(top,host.text(submit!=null?"输入片名":uri?"输入片源地址":"输入片源名称",21,W,true),40);
        String[] labels={"拼音","abc","ABC","符号"};
        for(int i=0;i<modes.length;i++){
            int which=i;
            modes[i]=key(top,labels[i],80,38,17,()->mode(which));
        }
        key(top,"系统键盘",109,38,16,()->finish(true));
        host.gap(sheet,13);
        LinearLayout input=line(59);input.setBackground(host.rounded(0xff09090d,10));host.pad(input,18,0);
        preview=host.single("",23,W,true);preview.setEllipsize(android.text.TextUtils.TruncateAt.START);
        host.flex(input,preview,55);host.gap(input,10);
        composition=host.single("",20,PINK,true);composition.setMaxWidth(host.dp(380));
        host.add(input,composition,H,54);
        host.gap(sheet,11);
        LinearLayout candidates=line(47);
        for(int i=0;i<PAGE;i++){
            int n=i;
            options[i]=key(candidates,"",i==0?188:i==1?146:0,44,19,()->choose(n));
        }
        previous=key(candidates,"上页",72,44,15,()->page(-1));
        next=key(candidates,"下页",72,44,15,()->page(1));
        host.gap(sheet,9);
        for(int row=0;row<4;row++){
            LinearLayout r=line(57);
            for(int col=0;col<10;col++){
                int n=row*10+col;
                keys[n]=key(r,"",0,49,22,()->type(keys[n].getText().toString()));
            }
            if(row==0)key(r,"退格",119,49,18,this::erase);
            if(row==1)key(r,"空格",119,49,18,()->type(" "));
            if(row==2)key(r,"清空",119,49,18,()->{value=raw="";refresh();});
            if(row==3){
                TextView done=key(r,submit==null?"完成":"搜索",119,49,19,()->finish(false));
                host.focusButton(done,0xff8c172b,W);
            }
            // One press from the left edge reaches the row action; the right edge wraps back.
            View action=r.getChildAt(r.getChildCount()-1);
            keys[row*10].setNextFocusLeftId(action.getId());
            action.setNextFocusRightId(keys[row*10].getId());
        }
        host.gap(sheet,8);
        hint=host.single("",15,MUTE,false);
        host.add(sheet,hint,W,27);mode(mode);
    }
    private void mode(int nextMode){
        if(nextMode!=PINYIN){value+=nextMode==UPPER?raw.toUpperCase(Locale.ROOT):raw;raw="";}
        mode=nextMode;
        for(int i=0;i<modes.length;i++)
            host.focusButton(modes[i],mode==i?0xfff3f3f6:KEY,mode==i?BG:W);
        for(int i=0;i<keys.length;i++){
            String row=(mode==SYMBOLS?MARK:ABC)[i/10];
            String v=String.valueOf(row.charAt(i%10));
            if(mode==UPPER||mode==PINYIN)v=v.toUpperCase(Locale.ROOT);
            keys[i].setText(v);
        }
        refresh();
    }
    private void type(String ch){
        if(mode==PINYIN&&ch.length()==1&&Character.isLetter(ch.charAt(0))){
            if(raw.length()<30)raw+=ch.toLowerCase(Locale.ROOT);
        }else{
            if(!raw.isEmpty()){
                if(ch.equals(" ")&&!choices.isEmpty()){choose(0);return;}
                if(!choices.isEmpty()&&choices.get(0).used==raw.length())choose(0);
                else {value+=raw;raw="";}
            }
            value+=ch;
        }
        refresh();
    }
    private void erase(){
        if(!raw.isEmpty())raw=raw.substring(0,raw.length()-1);
        else if(!value.isEmpty())value=value.substring(0,value.offsetByCodePoints(value.length(),-1));
        refresh();
    }
    private String[] shortcuts(){
        if(uri)return new String[]{"https://","/api.php/","provide/","vod",".com","/"};
        if(submit==null)return new String[]{"资源","影视","电影","剧集","高清","备用"};
        return new String[]{"山海情","流浪地球","西游记","哪吒","三体","狂飙"};
    }
    private void choose(int i){
        if(raw.isEmpty()){
            String word=shortcuts()[i];
            if(uri&&i==0)value=word+value.replaceFirst("^https?://","");
            else if(submit!=null)value=word;
            else value+=word;
        }else if(offset+i<choices.size()){
            TvPinyin.Choice choice=choices.get(offset+i);
            value+=choice.text;raw=raw.substring(choice.used);
        }
        refresh();
    }
    private void page(int n){
        int position=offset+PAGE*n;
        if(position>=0&&position<choices.size()){offset=position;renderOptions();}
    }
    private void refresh(){
        offset=0;
        choices=mode==PINYIN?engine.choices(raw):Collections.emptyList();
        boolean empty=value.isEmpty()&&raw.isEmpty();
        preview.setTextColor(empty?MUTE:W);
        preview.setText(empty?(uri?"输入 HTTPS 接口地址":mode==PINYIN?"拼音选字，或输入片名首字母":"使用方向键选择字符"):value);
        composition.setText(raw.isEmpty()?"":raw+"  ·  拼音");
        if(mode==PINYIN)hint.setText(raw.isEmpty()?
                (submit==null?"拼音逐字选取    ·    按返回保留已选文字":"例如输入 SHQ 可选「山海情」    ·    支持逐字拼音，ü 用 V    ·    按返回保留已选文字"):
                choices.isEmpty()?"没有匹配项，试试逐字拼音；切换到 abc 可保留字母":"上移选择候选字    ·    空格选首项    ·    上页 / 下页查看更多");
        else hint.setText("方向键选择，确认键输入    ·    按返回保留文字");
        renderOptions();
    }
    private void renderOptions(){
        View old=dialog.getCurrentFocus();
        for(int n=0;n<PAGE;n++){
            String word=raw.isEmpty()?shortcuts()[n]:offset+n<choices.size()?choices.get(offset+n).text:"";
            TextView b=options[n];b.setText(word);
            b.setTextSize(0,host.dp(word.length()>3&&n>=2?14:18));
            b.setEnabled(!word.isEmpty());b.setFocusable(!word.isEmpty());
            host.focusButton(b,word.isEmpty()?0xff202027:LIGHT,W);
        }
        availability(previous,offset>0);
        availability(next,offset+PAGE<choices.size());
        if(old!=null&&!old.isFocusable()){
            if(options[0].isFocusable())options[0].requestFocus();else keys[0].requestFocus();
        }
    }
    private void availability(TextView b,boolean enabled){
        b.setEnabled(enabled);b.setFocusable(enabled);b.setAlpha(enabled?1f:.38f);
    }
    private boolean dispatch(int k,KeyEvent event){
        if(k==KEYCODE_DPAD_CENTER||k==KEYCODE_ENTER||k==KEYCODE_NUMPAD_ENTER||k==KEYCODE_BUTTON_A){
            View selected=dialog.getCurrentFocus();
            if(event.getAction()==ACTION_UP&&!event.isCanceled()&&selected!=null)selected.performClick();
            return true;
        }
        if(k==KEYCODE_SEARCH){
            if(event.getAction()==ACTION_UP)finish(false);
            return true;
        }
        if(k==KEYCODE_DEL||k==KEYCODE_CLEAR){
            if(event.getAction()==ACTION_DOWN){
                if(k==KEYCODE_CLEAR){value=raw="";refresh();}else erase();
            }
            return true;
        }
        if(k==KEYCODE_PAGE_UP||k==KEYCODE_PAGE_DOWN){
            if(event.getAction()==ACTION_DOWN)page(k==KEYCODE_PAGE_UP?-1:1);
            return true;
        }
        int code=event.getUnicodeChar();
        if(code>=32&&code<127){
            if(event.getAction()==ACTION_DOWN)type(String.valueOf((char)code));
            return true;
        }
        return false;
    }
}
