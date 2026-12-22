package com.arkies.macro.imaging;
import android.graphics.Bitmap;
import android.graphics.Color;
public final class DetailEngine {
 private DetailEngine(){}
 private static int l(int p){return (54*Color.red(p)+183*Color.green(p)+19*Color.blue(p))>>8;}
 private static int clamp(int v){return Math.max(0,Math.min(255,v));}
 public static void enhance(Bitmap image,float strength){
  if(!image.isMutable())throw new IllegalArgumentException("Mutable bitmap required");
  int w=image.getWidth(),h=image.getHeight();if(w<3||h<3)return;
  int[] a=new int[w],b=new int[w],c=new int[w],out=new int[w];
  image.getPixels(a,0,w,0,0,w,1);image.getPixels(b,0,w,0,1,w,1);
  for(int y=1;y<h-1;y++){
   image.getPixels(c,0,w,0,y+1,w,1);System.arraycopy(b,0,out,0,w);
   for(int x=1;x<w-1;x++){
    int p=b[x],v=l(p),left=l(b[x-1]),right=l(b[x+1]),up=l(a[x]),down=l(c[x]);
    float detail=v-(left+right+up+down+4*v)/8f;
    float edge=Math.max(Math.abs(left-right),Math.abs(up-down));
    if(Math.abs(detail)<3||edge>65||v<24||v>235)continue;
    int delta=Math.round(Math.max(-7,Math.min(7,detail*Math.max(0,Math.min(1,strength)))));
    int r=Color.red(p),g=Color.green(p),bl=Color.blue(p);
    delta=Math.max(-Math.min(r,Math.min(g,bl)),Math.min(255-Math.max(r,Math.max(g,bl)),delta));
    out[x]=Color.argb(Color.alpha(p),clamp(r+delta),clamp(g+delta),clamp(bl+delta));
   }
   image.setPixels(out,0,w,0,y,w,1);int[] tmp=a;a=b;b=c;c=tmp;
  }
 }
}
