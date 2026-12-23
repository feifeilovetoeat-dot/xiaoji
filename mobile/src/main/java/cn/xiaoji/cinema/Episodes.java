package cn.xiaoji.cinema;

import android.view.*;
import androidx.recyclerview.widget.*;
import android.widget.*;
import static cn.xiaoji.cinema.Library.*;
import static cn.xiaoji.cinema.Screen.*;

final class Episodes {
    final Watch w;
    final Movie film;
    final int size;
    int start;
    boolean reverse;
    Screen.Pane sheet;
    Episodes(Watch watch){
        w=watch;film=w.current;size=film.episodes.size();start=w.idx/30*30;
    }
    void select(int n){
        Motion.tick(w.frame);if(sheet!=null)sheet.dismiss();
        if(w.current!=film||!w.ready)return;
        if(w.cast.remote!=null){w.cast.switchTo(n);return;}
        if(n!=w.idx)w.play(n,History.resume(w.original,n),true);
        else if(!w.player.getPlayWhenReady())w.togglePlayback();
    }
    View cell(int n){
        FrameLayout cell=new FrameLayout(w);
        boolean active=w.idx==n,seen=History.seen(w.original,n);
        var bg=w.rounded(active?w.tint(34):0x0fffffff,9);
        cell.setBackground(bg);
        LinearLayout line=w.row();line.setGravity(Gravity.CENTER);
        if(active)w.add(line,w.icon(19,w.RED,14,"",null),17,20);
        TextView num=w.single(""+(n+1),15,active?w.RED:seen?w.MUTE:W,active);
        if(size>=1000){
            num.setAutoSizeTextTypeUniformWithConfiguration(10,14,1,2);num.setGravity(Gravity.CENTER);
            w.flex(line,num,W);
        }else w.add(line,num,H,H);w.add(cell,line,W,W);
        if(seen&&!active)w.layer(cell,w.icon(18,w.MUTE,11,"看完",null),12,12,Gravity.RIGHT|Gravity.BOTTOM,4,3);
        long d=pref.getLong("length:"+History.key(w.original,n),0);
        long t=active?w.player.getCurrentPosition():pos(w.original,n);
        if(d<=0&&active)d=w.player.getDuration();
        if(d>0&&t>0&&!seen){
            ProgressBar bar=new ProgressBar(w,null,android.R.attr.progressBarStyleHorizontal);
            bar.setProgressTintList(android.content.res.ColorStateList.valueOf(w.RED));bar.setProgress((int)(100*t/d));
            w.pad(bar,6,0);w.layer(cell,bar,W,4,Gravity.BOTTOM,0,3);
        }
        cell.setContentDescription(film.episodes.get(n).name+(active?" 当前集":seen?" 已看完":""));
        w.click(cell,()->select(n));return cell;
    }
    void inline(){
        LinearLayout h=w.row();w.flex(h,w.single("选集",18,W,true),44);
        TextView all=w.button("全部 "+size+" 集  ›",0,w.MUTE,this::open);w.pad(all,3,0);w.add(h,all,H,44);w.add(w.info,h,W,H);
        // Fill the actual viewport with a whole number of cells, even on fractional densities.
        RecyclerView rail=new RecyclerView(w);rail.setItemAnimator(null);rail.setHasFixedSize(true);
        LinearLayoutManager layout=new LinearLayoutManager(w,RecyclerView.HORIZONTAL,false);
        rail.setLayoutManager(layout);
        int visible=Math.max(3,(w.width()-34)/(size>=1000?68:60));
        rail.setAdapter(new RecyclerView.Adapter<RecyclerView.ViewHolder>(){
            public int getItemCount(){return size;}
            public RecyclerView.ViewHolder onCreateViewHolder(ViewGroup parent,int type){
                return new RecyclerView.ViewHolder(new FrameLayout(w)){};
            }
            public void onBindViewHolder(RecyclerView.ViewHolder holder,int n){
                FrameLayout slot=(FrameLayout)holder.itemView;
                int space=w.dp(8),span=rail.getWidth()+space;
                int width=span*(n%visible+1)/visible-span*(n%visible)/visible-space;
                RecyclerView.LayoutParams lp=new RecyclerView.LayoutParams(Math.max(1,width),W);
                lp.rightMargin=n+1<size?space:0;
                slot.setLayoutParams(lp);slot.removeAllViews();w.add(slot,cell(n),W,W);
            }
        });
        w.add(w.info,rail,W,46);
        int first=Math.min(Math.max(0,size-visible),Math.max(0,w.idx-visible/2));
        layout.scrollToPositionWithOffset(first,0);
        w.gap(w.info,17);
    }
    int lower(int group){return reverse?Math.max(0,size-(group+1)*30):group*30;}
    int upper(int group){return reverse?size-group*30:Math.min(size,group*30+30);}
    int group(){return reverse?(size-1-start)/30:start/30;}
    void refreshGrid(int direction){
        draw();
        View grid=sheet.content.getChildAt(2);
        if(grid!=null)Motion.reveal(grid,direction*w.dp(15),0,185);
    }
    void open(){
        if(w.current!=film||size==0)return;
        sheet=w.new Pane("选集");
        TextView sort=w.button("⇅  倒序",0,w.MUTE,()->{});
        w.click(sort,()->{reverse=!reverse;sort.setText(reverse?"⇅  正序":"⇅  倒序");start=lower(0);refreshGrid(reverse?-1:1);Motion.tick(sort);});
        w.add(sheet.head,sort,H,42);
        LinearLayout foot=w.row();w.flex(foot,w.single("✓ 已看完",13,w.MUTE,false),42);
        w.add(foot,w.button("批量缓存",0,w.RED,()->{sheet.dismiss();if(film==w.current)Offline.saveEpisode(w,film,w.idx);}),H,45);
        w.add(sheet.foot,foot,W,H);draw();sheet.open();
    }
    void draw(){
        LinearLayout list=sheet.content;list.removeAllViews();
        w.add(list,w.single(film.title+"  ·  共 "+size+" 集  ·  当前 "+film.episodes.get(w.idx).name,13,w.MUTE,false),W,30);
        LinearLayout groups=w.row();
        int pages=(size+29)/30;
        for(int i=0;i<pages;i++){
            int offset=lower(i),end=upper(i);
            String label=reverse?end+" – "+(offset+1):(offset+1)+" – "+end;
            TextView range=w.button(label,0,offset==start?w.RED:w.MUTE,()->{
                if(start==offset)return;
                int direction=Integer.compare(offset,start);
                start=offset;Motion.tick(list);refreshGrid(reverse?-direction:direction);
            });
            range.setSelected(offset==start);w.add(groups,range,H,44);
        }
        HorizontalScrollView tabs=w.strip(groups);w.add(list,tabs,W,H);
        tabs.post(()->{View v=groups.getChildAt(group());if(v!=null)tabs.scrollTo(Math.max(0,v.getLeft()-(tabs.getWidth()-v.getWidth())/2),0);});
        int count=upper(group())-start;
        LinearLayout cells=w.col();w.add(list,cells,W,H);
        if(pages>1)cells.setMinimumHeight(w.dp(318));
        w.gap(cells,5);
        for(int i=0;i<count;i+=5){
            LinearLayout row=w.gridRow(cells);
            for(int j=0;j<5;j++){
                if(j>0)w.gap(row,8);
                int n=start+(reverse?count-i-j-1:i+j);
                w.flex(row,i+j<count?cell(n):new Space(w),45);
            }
        }
        sheet.area.post(()->{
            int index=w.idx-start;
            if(index>=0&&index<count){
                int row=(reverse?count-index-1:index)/5;
                int y=w.dp(96+row*53);
                sheet.area.scrollTo(0,y>sheet.area.getHeight()-w.dp(22)?y-sheet.area.getHeight()/2:0);
            }else sheet.area.scrollTo(0,0);
        });
    }
}
