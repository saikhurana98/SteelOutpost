import com.steeloutpost.core.*; import java.awt.*; import java.awt.image.*; import java.io.File; import javax.imageio.ImageIO;
public class Icon { public static void main(String[] a) throws Exception { if (a.length > 0 && a[0].equals("apple")) {
  // Same tank framing as Android. iOS supplies the rounded mask itself.
  BufferedImage hero=ImageIO.read(new File("art/png/menu.png"));
  BufferedImage icon=new BufferedImage(1024,1024,BufferedImage.TYPE_INT_RGB);
  Graphics2D g=icon.createGraphics();
  g.setRenderingHint(RenderingHints.KEY_INTERPOLATION,RenderingHints.VALUE_INTERPOLATION_BICUBIC);
  g.drawImage(hero,0,0,1024,1024,1020,255,1420,655,null);
  g.dispose();
  ImageIO.write(icon,"png",new File("ios/App/Assets.xcassets/AppIcon.appiconset/AppIcon.png"));
  return;
 }
 String[] n={"mdpi","hdpi","xhdpi","xxhdpi","xxxhdpi"}; int[] s={48,72,96,144,192};
 for(int i=0;i<5;i++){ BufferedImage im=new BufferedImage(s[i],s[i],2); Graphics2D q=im.createGraphics(); q.scale(s[i]/192.0,s[i]/192.0); Shot.J g=new Shot.J(q);
  java.awt.geom.RoundRectangle2D rr=new java.awt.geom.RoundRectangle2D.Float(6,6,180,180,76,76); BufferedImage hero=ImageIO.read(new File("art/png/menu.png")); BufferedImage t=new BufferedImage(576,576,2); Graphics2D z=t.createGraphics(); z.setRenderingHint(RenderingHints.KEY_ANTIALIASING,RenderingHints.VALUE_ANTIALIAS_ON); z.scale(3,3); z.fill(rr); z.setComposite(AlphaComposite.SrcIn); z.setRenderingHint(RenderingHints.KEY_INTERPOLATION,RenderingHints.VALUE_INTERPOLATION_BICUBIC); z.drawImage(hero,6,6,186,186,1020,255,1420,655,null); z.setComposite(AlphaComposite.SrcOver); z.setColor(new Color(0xFF1B221C)); z.setStroke(new BasicStroke(5)); z.draw(rr); q.drawImage(t.getScaledInstance(192,192,java.awt.Image.SCALE_SMOOTH),0,0,null);
  File f=new File("res/mipmap-"+n[i]); f.mkdirs(); ImageIO.write(im,"png",new File(f,"ic_launcher.png")); } } }
