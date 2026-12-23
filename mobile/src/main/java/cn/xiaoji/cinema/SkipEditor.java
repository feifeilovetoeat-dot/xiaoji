package cn.xiaoji.cinema;

import android.graphics.*;
import android.text.*;
import android.view.*;
import android.view.inputmethod.*;
import android.widget.*;
import static cn.xiaoji.cinema.Screen.*;
import static cn.xiaoji.cinema.Library.pref;

/** Keeps both edits local until the user explicitly commits the pair. */
@androidx.annotation.OptIn(markerClass=androidx.media3.common.util.UnstableApi.class)
final class SkipEditor {
    private final Watch w;
    private final Screen.Pane pane;
    private final TextView error;
    private final EditText[] fields=new EditText[2];
    private static final String[] KEYS={"intro","end"};

    SkipEditor(Watch parent){
        w=parent;
        pane=w.new Pane("自动跳过");
        error=w.text("请输入 0 到 600 之间的整数",13,0xffff8590,false);
    }
    void open(){
        TextView reset=w.button("重置",0,w.MUTE,()->{
            for(EditText f:fields)f.setText("0");
            closeKeyboard();Motion.tick(pane.head);
        });
        w.pad(reset,10,0);w.add(pane.head,reset,H,44);
        TextView save=w.button("保存",0,w.RED,this::save);
        save.setTextSize(16);w.pad(save,4,0);w.add(pane.head,save,48,44);
        w.add(pane.content,w.single("仅应用于《"+w.original.title+"》",13,w.MUTE,false),W,21);
        for(int i=0;i<2;i++){
            w.gap(pane.content,12);row(i,i==0?"片头":"片尾");
        }
        error.setVisibility(View.GONE);w.add(pane.content,error,W,30);
        pane.open(false);
    }
    void closeKeyboard(){
        w.getSystemService(InputMethodManager.class)
            .hideSoftInputFromWindow(pane.head.getWindowToken(),0);
        ((View)pane.head.getParent()).requestFocus();
    }
    int value(EditText field){
        try{
            int n=Integer.parseInt(field.getText().toString());
            return n>=0&&n<=600?n:-1;
        }catch(NumberFormatException ex){return -1;}
    }
    void row(int i,String label){
        LinearLayout line=w.row();w.flex(line,w.text(label,16,W,true),44);
        EditText input=fields[i]=new EditText(w);
        input.setTag(KEYS[i]);input.setContentDescription(label+"秒数");
        input.setInputType(InputType.TYPE_CLASS_NUMBER);input.setSingleLine();
        input.setTextSize(20);input.setGravity(Gravity.CENTER);
        input.setSelectAllOnFocus(true);input.setTextColor(W);
        input.setBackground(w.rounded(w.DIM,10));w.pad(input,3,0);
        input.setVisibility(View.GONE);w.add(line,input,64,40);
        TextView unit=w.text(" 秒",14,w.MUTE,false);unit.setVisibility(View.GONE);w.add(line,unit,H,40);
        TextView stamp=w.single("",22,w.RED,true);stamp.setFontFeatureSettings("tnum");
        stamp.setGravity(Gravity.CENTER_VERTICAL|Gravity.RIGHT);
        w.click(stamp,()->{
            stamp.setVisibility(View.GONE);input.setVisibility(View.VISIBLE);unit.setVisibility(View.VISIBLE);
            input.requestFocus();input.selectAll();
            input.post(()->w.getSystemService(InputMethodManager.class).showSoftInput(input,0));
        });
        w.add(line,stamp,H,44);
        input.setOnFocusChangeListener((v,on)->{
            if(!on&&value(input)>=0){
                input.setVisibility(View.GONE);unit.setVisibility(View.GONE);stamp.setVisibility(View.VISIBLE);
            }
        });
        input.setImeOptions(EditorInfo.IME_ACTION_DONE);
        input.setOnEditorActionListener((v,a,e)->{
            if(value(input)<0)error.setVisibility(View.VISIBLE);else closeKeyboard();
            return true;
        });
        w.add(pane.content,line,W,H);
        Ruler ruler=new Ruler();ruler.setContentDescription(label+"，秒");ruler.setTag(KEYS[i]+"-scale");
        w.add(pane.content,ruler,W,50);
        ruler.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener(){
            public void onStartTrackingTouch(SeekBar bar){}
            public void onStopTrackingTouch(SeekBar bar){}
            public void onProgressChanged(SeekBar bar,int n,boolean user){
                if(value(input)!=n)input.setText(String.valueOf(n));
            }
        });
        input.addTextChangedListener(new TextWatcher(){
            public void beforeTextChanged(CharSequence s,int a,int b,int c){}
            public void onTextChanged(CharSequence s,int a,int b,int c){}
            public void afterTextChanged(Editable s){
                int n=value(input);
                if(n<0)return;
                if(fields[1]==null||value(fields[1-i])>=0)error.setVisibility(View.GONE);
                stamp.setText(clock(n*1000L));stamp.setTextColor(n==0?w.MUTE:w.RED);
                stamp.setContentDescription(label+" "+n+" 秒，点按输入秒数");
                ruler.setProgress(n);ruler.invalidate();
            }
        });
        input.setText(String.valueOf(w.skip(KEYS[i])));
    }
    void save(){
        android.content.SharedPreferences.Editor edit=pref.edit();
        for(int i=0;i<fields.length;i++){
            int n=value(fields[i]);
            if(n<0){
                error.setVisibility(View.VISIBLE);fields[i].requestFocus();fields[i].selectAll();return;
            }
            edit.putInt(KEYS[i]+":"+w.original.key(),n);
        }
        edit.apply();w.ending=false;Motion.tick(pane.head);pane.dismiss();
        long intro=w.skip("intro")*1000L;
        if(w.ready&&w.player.getDuration()>intro&&w.player.getCurrentPosition()<intro)w.player.seekTo(intro);
        w.toast("已保存本片设置");
    }

    /** Fixed playhead, one second per division. Retain native range and keyboard semantics. */
    final class Ruler extends SeekBar {
        final Paint ink=new Paint(Paint.ANTI_ALIAS_FLAG);
        final int step=w.dp(6),slop=ViewConfiguration.get(w).getScaledTouchSlop();
        float start;
        int initial;
        boolean moved;
        Ruler(){
            super(w);setMax(600);setKeyProgressIncrement(1);setBackground(null);
            setThumb(null);setProgressDrawable(null);setPadding(0,0,0,0);
            ink.setTextSize(w.dp(10));ink.setTextAlign(Paint.Align.CENTER);
        }
        @Override protected synchronized void onDraw(Canvas c){
            float center=getWidth()/2f;
            int now=getProgress(),radius=getWidth()/(step*2)+1;
            for(int i=-radius;i<=radius;i++){
                int second=now+i;
                float x=center+i*step;
                boolean valid=second>=0&&second<=600;
                float fade=Math.min(1,Math.max(0,(center-Math.abs(i*step))/w.dp(25f)));
                ink.setColor(valid?i<0?w.RED:0xffaeb4c0:0xff565963);
                ink.setAlpha((int)(fade*(valid?second%5==0?225:115:65)));
                ink.setStrokeWidth(w.dp(1));
                if(i!=0)c.drawLine(x,w.dp(22),x,w.dp(second%10==0?3:second%5==0?8:13),ink);
                if(valid&&second%10==0){
                    ink.setColor(w.MUTE);ink.setAlpha((int)(fade*225));
                    c.drawText(String.valueOf(second)+"s",x,w.dp(39),ink);
                }
            }
            ink.setColor(now==0?w.MUTE:w.RED);
            c.drawRoundRect(center-w.dp(1.5f),0,center+w.dp(1.5f),w.dp(26),w.dp(2),w.dp(2),ink);
        }
        @Override public boolean onTouchEvent(MotionEvent e){
            float x=e.getX();
            switch(e.getActionMasked()){
                case MotionEvent.ACTION_DOWN:
                    initial=getProgress();start=x;moved=false;return true;
                case MotionEvent.ACTION_CANCEL:
                    if(moved)setProgress(initial);
                    return true;
                case MotionEvent.ACTION_MOVE:
                case MotionEvent.ACTION_UP:
                    if(!moved&&Math.abs(x-start)>slop){
                        moved=true;getParent().requestDisallowInterceptTouchEvent(true);closeKeyboard();
                    }
                    boolean up=e.getActionMasked()==MotionEvent.ACTION_UP;
                    if(moved||up){
                        int before=getProgress();
                        setProgress(initial+Math.round((moved?start-x:x-getWidth()/2f)/step));
                        if(before/5!=getProgress()/5)Motion.tick(this);
                        invalidate();
                        if(up&&!moved){closeKeyboard();performClick();}
                    }
                    return true;
                default:return true;
            }
        }
        @Override public boolean performClick(){super.performClick();return true;}
    }
}
