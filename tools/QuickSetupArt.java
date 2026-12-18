import java.awt.*;
import java.awt.geom.*;
import java.awt.image.BufferedImage;
import java.nio.file.*;
import javax.imageio.ImageIO;

/** Run from the addon directory with java tools/QuickSetupArt.java to rebuild the UI atlas. */
public final class QuickSetupArt {
    static final int INK = 0x0c1728, MINT = 0x50f4c3, GOLD = 0xffcb31;
    static final BufferedImage atlas = new BufferedImage(1024, 512, BufferedImage.TYPE_INT_ARGB);
    static final Graphics2D g = atlas.createGraphics();

    static void poly(int color, double... points) {
        var path = new Path2D.Double();
        path.moveTo(points[0], points[1]);
        for (int i = 2; i < points.length; i += 2) path.lineTo(points[i], points[i+1]);
        path.closePath();
        g.setColor(new Color(color));
        g.fill(path);
    }

    static void circle(double x, double y, double r, int color) {
        g.setColor(new Color(color));
        g.fill(new Ellipse2D.Double(x-r, y-r, r*2, r*2));
    }

    static void point(int x, int y, int color) {
        circle(x, y, 4.3, INK);
        circle(x, y, 3.15, color);
    }

    static void block(double cx, double y, double w, double h) {
        double x = cx - w / 2, r = cx + w / 2, b = y + h;
        double d = Math.min(2.5, Math.min(w * .19, h * .23));
        poly(0x627692, x,y+d, x+d,y, r-d,y, r,y+d, r,b, x,b);
        poly(0xbfcfe5, x,y+d, x+d,y, r-d,y, r,y+d);
        poly(0x879db9, x,y+d, r-d,y+d, r-d,b-.7, x,b-.7);
        poly(0x9fb4cc, x,y+d, x+d,y+d, x+d,b-.7, x,b-.7);
        poly(0x7085a1, r-d,y+d, r-d,y, r,y+d, r,b, r-d,b-.7);
    }

    static void limb(double x1, double y1, double x2, double y2, double w) {
        var before = g.getTransform();
        g.translate(x1,y1);
        g.rotate(Math.atan2(x1-x2, y2-y1));
        block(0, 0, w, Math.hypot(x2-x1, y2-y1));
        g.setTransform(before);
    }

    static void body(boolean headset) {
        block(0,18,8,11);
        block(0,41,16,18);
        for (int s : new int[]{-1,1}) {
            limb(s*10,29,s*26,43,10);
            circle(s*26,43,4.3,0x516780);
            limb(s*26,43,s*39,57,9);
            limb(s*38,55,s*44,62,10);
        }
        block(0,25,22,20);
        block(0,53,24,10);
        block(0,2,19,19);
        if (headset) {
            poly(0x506783,-12,8,-8,5,8,5,12,8,12,16,-12,16);
            poly(0x26394f,-10,8,-8,7,8,7,10,8,10,15,-10,15);
            poly(0x415773,-9,8,-5,8,-8,14,-9,14);
        }
    }

    static void figure(int mode) {
        var before = g.getTransform();
        g.translate(56+128*mode,0);
        for (int s : new int[]{-1,1}) {
            limb(s*6,60,s*11,85,11);
            circle(s*11,85,4.5,0x536982);
            limb(s*11,85,s*15,111,10);
            block(s*16,108,15,10);
        }
        body(true);
        point(0,11,GOLD);
        if (mode >= 1) point(0,58,MINT);
        for (int s : new int[]{-1,1}) {
            point(s*41,58,GOLD);
            if (mode >= 1) point(s*16,113,MINT);
            if (mode >= 2) point(s*11,85,MINT);
            if (mode >= 3) point(s*26,43,MINT);
        }
        g.setTransform(before);
    }

    public static void main(String[] args) throws Exception {
        g.scale(2,2);
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        for (int mode = 0; mode < 4; mode++) figure(mode);
        var before = g.getTransform();
        g.translate(32,128);
        g.scale(.62,.62);
        body(false);
        g.setTransform(before);
        for (int s : new int[]{-1,1}) {
            limb(96+s*9,137,96+s*23,154,11);
            limb(96+s*22,152,96+s*28,159,12);
        }
        g.setStroke(new BasicStroke(1.8f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        g.setColor(new Color(MINT));
        g.drawRoundRect(134,132,20,13,4,4);
        g.drawRoundRect(131,136,26,12,3,3);
        g.setColor(new Color(INK));
        g.fillRect(135,137,18,7);
        poly(INK,139,150,143,144,145,144,149,150);
        poly(MINT,138,149,142,144,146,144,150,149,148,149,145,146,143,146,140,149);
        for(int n=0; n<8; n++) {
            g.rotate(Math.PI/4,172,140);
            g.setColor(new Color(0xe3eaf4));
            g.fillRect(170,130,4,5);
        }
        circle(172,140,8,0xe3eaf4);
        circle(172,140,3.7,0x25344a);
        g.setColor(new Color(0xe3eaf4));
        g.setStroke(new BasicStroke(1.2f));
        g.drawOval(193,129,12,12);
        circle(215,135,6.7,MINT);
        poly(INK,211,135,212.3,133.7,214,135.5,217.8,131.8,219.2,133.2,214,138.5);
        circle(230,134,5,GOLD);
        circle(246,134,5,MINT);
        g.dispose();
        Path file = Path.of("src/main/resources/assets/ysmvr/textures/gui/quick_setup.png");
        Files.createDirectories(file.getParent());
        ImageIO.write(atlas,"png",file.toFile());
    }
}
