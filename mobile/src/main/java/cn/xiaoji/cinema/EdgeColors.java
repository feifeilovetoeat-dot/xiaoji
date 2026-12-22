package cn.xiaoji.cinema;

import android.graphics.*;

/** Progressive, edge-aware strips. Each strip spans both sides of the video boundary. */
final class EdgeColors {
    private final int width,height,extent,overlap,stride;
    private final int[] source,pixels,rowBuffer;
    private final int[][] sums;
    private final Bitmap leftStrip,rightStrip;
    private final Paint smooth=new Paint(Paint.FILTER_BITMAP_FLAG|Paint.DITHER_FLAG);
    private final Rect src=new Rect(),dst=new Rect();

    EdgeColors(int w,int h,int e){
        width=w;height=h;extent=e;
        overlap=Math.max(3,Math.round(w*.028f));
        stride=extent+overlap;
        rowBuffer=new int[e];
        source=new int[w*h];pixels=new int[2*stride*h];
        sums=new int[3][(w+1)*(h+1)];
        leftStrip=Bitmap.createBitmap(stride,h,Bitmap.Config.ARGB_8888);
        rightStrip=Bitmap.createBitmap(stride,h,Bitmap.Config.ARGB_8888);
    }
    private static float ease(float t){return t*t*(3-2*t);}

    void update(Bitmap small){
        small.getPixels(source,0,width,0,0,width,height);
        // Only the first/last few columns can contribute. Build summed areas from each edge inward.
        int depth=Math.min(width/2,Math.max(extent,overlap+4));
        for(int side=0;side<2;side++){
            for(int y=0;y<height;y++){
                int row=(y+1)*(width+1),r=0,g=0,b=0;
                for(int x=0;x<depth;x++){
                    int pixel=source[y*width+(side==0?x:width-1-x)],i=row+1+x;
                    r+=(pixel>>16)&255;g+=(pixel>>8)&255;b+=pixel&255;
                    sums[0][i]=sums[0][i-width-1]+r;
                    sums[1][i]=sums[1][i-width-1]+g;
                    sums[2][i]=sums[2][i-width-1]+b;
                }
            }
            for(int x=-overlap;x<extent;x++){
                // The last outer and first inner column use identical samples,
                // even on moving scenes where the displayed frame has advanced.
                int inside=Math.max(0,-x-1);
                float t=Math.max(0,x)/(float)(extent-1);
                float blend=ease(inside/(float)(overlap-1));
                int alpha=Math.round(255*(1-blend));
                float gain=1-.15f*ease(t);
                int center=x<0?inside:Math.round(t*extent*.23f);
                int radius=Math.round(2*(1-blend)+extent*.57f*t*t);
                int dest=side==0?extent-1-x:stride+overlap+x;
                for(int y=0;y<height;y++){
                    int r=0,g=0,b=0;
                    for(int k=1;k<=3;k++){
                        int dx=radius*k/3,dy=(radius*k+1)/4;
                        int xa=Math.max(0,center-dx),xb=Math.min(depth,center+dx+1);
                        int ya=Math.max(0,y-dy),yb=Math.min(height,y+dy+1);
                        int tl=ya*(width+1)+xa,tr=tl+xb-xa,bl=yb*(width+1)+xa,br=bl+xb-xa;
                        int count=(xb-xa)*(yb-ya);
                        r+=(sums[0][br]-sums[0][bl]-sums[0][tr]+sums[0][tl])/count;
                        g+=(sums[1][br]-sums[1][bl]-sums[1][tr]+sums[1][tl])/count;
                        b+=(sums[2][br]-sums[2][bl]-sums[2][tr]+sums[2][tl])/count;
                    }
                    pixels[y*2*stride+dest]=Color.argb(alpha,Math.round(gain*r/3),
                        Math.round(gain*g/3),Math.round(gain*b/3));
                }
            }
            // Smooth steps caused by rounding the sample radius. Preserve the
            // pixel shared with the inner transition and never mix the sides.
            int step=side==0?-1:1;
            for(int y=0;y<height;y++){
                int seam=y*2*stride+(side==0?extent-1:stride+overlap);
                for(int x=0;x<extent;x++)rowBuffer[x]=pixels[seam+step*x];
                for(int x=1;x<extent-1;x++){
                    int a=rowBuffer[Math.max(0,x-2)],b=rowBuffer[x-1],c=rowBuffer[x],
                        d=rowBuffer[x+1],e=rowBuffer[Math.min(extent-1,x+2)];
                    int value=0xff000000;
                    for(int shift=0;shift<=16;shift+=8){
                        int sum=((a>>shift)&255)+4*((b>>shift)&255)+6*((c>>shift)&255)
                            +4*((d>>shift)&255)+((e>>shift)&255);
                        value|=((sum+8)/16)<<shift;
                    }
                    pixels[seam+step*x]=value;
                }
            }
        }
    }
    void publish(){
        leftStrip.setPixels(pixels,0,2*stride,0,0,stride,height);
        rightStrip.setPixels(pixels,stride,2*stride,0,0,stride,height);
    }
    void draw(Canvas canvas,int left,int right,int outerWidth,int h){
        src.set(0,0,extent,height);dst.set(0,0,left,h);
        canvas.drawBitmap(leftStrip,src,dst,smooth);
        src.set(overlap,0,stride,height);dst.set(right,0,outerWidth,h);
        canvas.drawBitmap(rightStrip,src,dst,smooth);
    }
    void drawOverlap(Canvas canvas,int w,int h,int margin){
        int band=Math.min(margin,Math.round(w*overlap/(float)width));
        src.set(extent,0,stride,height);dst.set(0,0,band,h);
        canvas.drawBitmap(leftStrip,src,dst,smooth);
        src.set(0,0,overlap,height);dst.set(w-band,0,w,h);
        canvas.drawBitmap(rightStrip,src,dst,smooth);
    }
}
