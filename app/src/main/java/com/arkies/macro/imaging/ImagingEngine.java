package com.arkies.macro.imaging;
import android.graphics.Bitmap;
import android.graphics.Color;
public final class ImagingEngine {
 private ImagingEngine(){}
 public static final class Analysis {
  public final float shadows,midtones,highlights;
  Analysis(float s,float m,float h){shadows=s;midtones=m;highlights=h;}
 }
 private static int lum(int p){return (54*Color.red(p)+183*Color.green(p)+19*Color.blue(p))>>8;}
 private static int clamp(float x){return Math.max(0,Math.min(255,Math.round(x)));}
 public static Analysis analyze(Bitmap image){
  int[] hist=new int[256];int count=0;
  int step=Math.max(1,Math.max(image.getWidth(),image.getHeight())/512);
  for(int y=0;y<image.getHeight();y+=step)for(int x=0;x<image.getWidth();x+=step){hist[lum(image.getPixel(x,y))]++;count++;}
  return new Analysis(percentile(hist,count,.05f),percentile(hist,count,.5f),percentile(hist,count,.95f));
 }
 private static int percentile(int[] h,int n,float p){int sum=0;for(int i=0;i<256;i++){sum+=h[i];if(sum>=n*p)return i;}return 255;}
 public static Bitmap process(Bitmap input){
  Analysis a=analyze(input);
  float lift=Math.max(0,Math.min(.12f,(105-a.midtones)/700f));
  float protect=Math.max(0,Math.min(.12f,(a.highlights-225)/250f));
  Bitmap out=Bitmap.createBitmap(input.getWidth(),input.getHeight(),Bitmap.Config.ARGB_8888);
  int[] row=new int[input.getWidth()];
  for(int y=0;y<input.getHeight();y++){
   input.getPixels(row,0,row.length,0,y,row.length,1);
   for(int x=0;x<row.length;x++){
    int p=row[x];float l=lum(p)/255f;
    float target=l+lift*4*l*(1-l)*(1-l)-protect*l*l*(1-l);
    float delta=(target-l)*255;
    float r=Color.red(p),g=Color.green(p),b=Color.blue(p),gray=lum(p);
    float sat=1+.06f*(1-Math.max(r,Math.max(g,b))/255f);
    float rr=gray+(r-gray)*sat+delta,gg=gray+(g-gray)*sat+delta,bb=gray+(b-gray)*sat+delta;
    row[x]=Color.argb(Color.alpha(p),clamp(rr),clamp(gg),clamp(bb));
   }
   out.setPixels(row,0,row.length,0,y,row.length,1);
  }
  return out;
 }
}
