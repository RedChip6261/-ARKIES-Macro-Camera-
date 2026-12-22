package com.arkies.macro.imaging;
import android.graphics.Bitmap;
import android.graphics.Color;
public final class FiveLevelEngine {
 private FiveLevelEngine(){}
 private static int clamp(float v){return Math.max(0,Math.min(255,Math.round(v)));}
 private static int luma(int p){return (54*Color.red(p)+183*Color.green(p)+19*Color.blue(p))>>8;}
 // Level 1: single-frame scene analysis; capture metadata integration pending.
 public static ImagingEngine.Analysis level1(Bitmap src){return ImagingEngine.analyze(src);}
 // Level 2: conservative edge-aware spatial denoising; not multi-frame fusion.
 public static Bitmap level2(Bitmap src){
  int w=src.getWidth(),h=src.getHeight();Bitmap out=Bitmap.createBitmap(w,h,Bitmap.Config.ARGB_8888);
  int[] a=new int[w],b=new int[w],c=new int[w],row=new int[w];
  for(int y=0;y<h;y++){
   src.getPixels(a,0,w,0,Math.max(0,y-1),w,1);src.getPixels(b,0,w,0,y,w,1);src.getPixels(c,0,w,0,Math.min(h-1,y+1),w,1);
   for(int x=0;x<w;x++){int p=b[x],l=luma(p);float r=0,g=0,bl=0,sum=0;
    for(int dy=-1;dy<=1;dy++){int[] line=dy<0?a:dy==0?b:c;for(int dx=-1;dx<=1;dx++){int q=line[Math.max(0,Math.min(w-1,x+dx))];float d=luma(q)-l;float k=1f/(1f+d*d/64f);if(dx==0&&dy==0)k*=4;r+=Color.red(q)*k;g+=Color.green(q)*k;bl+=Color.blue(q)*k;sum+=k;}}
    row[x]=Color.argb(Color.alpha(p),clamp(r/sum),clamp(g/sum),clamp(bl/sum));}
   out.setPixels(row,0,w,0,y,w,1);}
  return out;
 }
 // Level 3: fail-safe bypass until a validated segmentation model is available.
 public static Bitmap level3(Bitmap src){return src;}
 // Level 4: adaptive tone and restrained color grading.
 public static Bitmap level4(Bitmap src){Bitmap out=ImagingEngine.process(src);DetailEngine.enhance(out,.65f);return out;}
 // Level 5: reject excessive new highlight/shadow clipping.
 private static float clipped(Bitmap b){int n=0,k=0,step=Math.max(1,Math.max(b.getWidth(),b.getHeight())/512);for(int y=0;y<b.getHeight();y+=step)for(int x=0;x<b.getWidth();x+=step){int l=luma(b.getPixel(x,y));if(l<=2||l>=253)k++;n++;}return k/(float)Math.max(1,n);}
 public static boolean level5(Bitmap original,Bitmap output){return original.getWidth()==output.getWidth()&&original.getHeight()==output.getHeight()&&clipped(output)<=clipped(original)+.015f;}
 public static Bitmap process(Bitmap input){
  ImagingEngine.Analysis scene=level1(input);
  Bitmap clean=scene.midtones<90?level2(input):input;
  Bitmap result=null;
  try{result=level4(level3(clean));if(!level5(input,result)){result.recycle();return input.copy(Bitmap.Config.ARGB_8888,false);}return result;}
  finally{if(clean!=input&&clean!=result)clean.recycle();}
 }
}
