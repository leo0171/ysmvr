package com.elfmcys.ysmvr.lab;

import javax.imageio.ImageIO;
import javax.swing.*;
import java.awt.*;
import java.awt.event.*;
import java.awt.geom.*;
import java.awt.image.BufferedImage;
import java.nio.file.*;

/** Standalone Java 17 editor. The mod and the editor share only the pure motion and UI code. */
public final class DesktopSimulator extends JPanel implements LabCanvas {
    private final MotionLab lab;
    private Graphics2D g;
    private Shape oldClip;
    private double scale,ox,oy,mx=-1,my=-1;
    private Font font;
    private static String language;
    private static final Path PREFERENCE=MotionLab.defaultFolder().resolveSibling("desktop-language.txt");
    private static String initialLanguage() {
        String override=System.getProperty("ysmvr.lang");
        if(Texts.LANGUAGES.contains(override==null?"":override))return override;
        try {
            String saved=Files.readString(PREFERENCE).strip();
            if(Texts.LANGUAGES.contains(saved))return saved;
        } catch(java.io.IOException ignored) {}
        var locale=java.util.Locale.getDefault();
        return switch(locale.getLanguage()){
            case "zh" -> "Hant".equals(locale.getScript())||java.util.Set.of("TW","HK","MO").contains(locale.getCountry())?"zh_tw":"zh_cn";
            case "ko" -> "ko_kr";
            case "ja" -> "ja_jp";
            case "de" -> "de_de";
            case "fr" -> "fr_fr";
            case "es" -> "es_es";
            case "ru" -> "ru_ru";
            default -> "en_us";
        };
    }
    private static Font uiFont(String code) {
        String name=switch(code){
            case "ko_kr" -> "Malgun Gothic";
            case "ja_jp" -> "Meiryo";
            case "zh_tw","lzh" -> "Microsoft JhengHei";
            default -> "Microsoft YaHei";
        };
        return new Font(name,Font.PLAIN,12);
    }
    private void languageMenu(JFrame window) {
        JMenuBar bar=new JMenuBar();
        JMenu menu=new JMenu();
        ButtonGroup group=new ButtonGroup();
        Runnable refresh=()->{
            font=uiFont(language);
            menu.setFont(font.deriveFont(14f));
            menu.setText(Texts.tr("ysmvr.language")+"   /   "+Texts.tr("ysmvr.locale"));
            window.setTitle("YSMVR  ·  "+Texts.tr("ysmvr.main.fbt_simulator"));
            repaint();
        };
        for(String code:Texts.LANGUAGES) {
            var item=new JRadioButtonMenuItem(Texts.load(code).get("ysmvr.locale"),language.equals(code));
            item.setFont(uiFont(code).deriveFont(14f));
            item.addActionListener(e->{
                if(code.equals(language))return;
                Texts.select(code);
                language=code;
                lab.languageChanged();
                refresh.run();
                requestFocusInWindow();
                try {
                    Files.createDirectories(PREFERENCE.getParent());
                    Files.writeString(PREFERENCE,code);
                } catch(java.io.IOException err){System.err.println(err);}
            });
            group.add(item);menu.add(item);
        }
        bar.add(menu);
        window.setJMenuBar(bar);
        refresh.run();
    }
    private final Timer timer;
    private BufferedImage rendered;

    private DesktopSimulator(Runnable close) {
        font=uiFont(language);
        lab=new MotionLab(MotionLab.defaultFolder(),close);
        try {
            Path jar=Path.of(DesktopSimulator.class.getProtectionDomain().getCodeSource().getLocation().toURI());
            String source=System.getProperty("ysmvr.model");
            if(source==null)source=Files.readString(jar.resolveSibling("model-source.txt")).strip().replace("\ufeff","");
            Path path=Path.of(source);
            lab.avatar(YsmAvatar.open(path.isAbsolute()?path:jar.resolveSibling(path)));
        } catch(Exception e) {
            System.err.println("YSM avatar unavailable: "+e);
        }
        setBackground(new Color(0x080e18));
        setPreferredSize(new Dimension(1270,896));
        setFocusable(true);
        var mouse=new MouseAdapter() {
            private void location(MouseEvent e) {
                mx=(e.getX()-ox)/scale; my=(e.getY()-oy)/scale;
            }
            @Override public void mouseMoved(MouseEvent e) { location(e); }
            @Override public void mouseDragged(MouseEvent e) { location(e); lab.move(mx,my); }
            @Override public void mousePressed(MouseEvent e) {
                requestFocusInWindow();
                location(e);
                lab.down(mx,my,e.getButton()==MouseEvent.BUTTON1?0:1);
                repaint();
            }
            @Override public void mouseReleased(MouseEvent e) { lab.up(); }
            @Override public void mouseWheelMoved(MouseWheelEvent e) {
                location(e);
                lab.scroll(mx,my,-e.getPreciseWheelRotation());
            }
        };
        addMouseListener(mouse); addMouseMotionListener(mouse); addMouseWheelListener(mouse);
        addKeyListener(new KeyAdapter() {
            @Override public void keyPressed(KeyEvent e) {
                lab.key(switch(e.getKeyCode()) {
                    case KeyEvent.VK_ESCAPE -> "escape";
                    case KeyEvent.VK_SPACE -> "space";
                    case KeyEvent.VK_LEFT -> "left";
                    case KeyEvent.VK_RIGHT -> "right";
                    case KeyEvent.VK_HOME -> "home";
                    case KeyEvent.VK_END -> "end";
                    case KeyEvent.VK_R -> "r";
                    case KeyEvent.VK_O -> "o";
                    case KeyEvent.VK_S -> "s";
                    case KeyEvent.VK_K -> "k";
                    default -> "";
                });
            }
        });
        timer=new Timer(16,e->repaint());
    }

    @Override public void addNotify() { super.addNotify();timer.start(); }
    @Override public void removeNotify() { timer.stop();super.removeNotify(); }

    @Override protected void paintComponent(Graphics graphics) {
        super.paintComponent(graphics);
        g=(Graphics2D)graphics.create();
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING,RenderingHints.VALUE_ANTIALIAS_ON);
        g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING,RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
        g.setRenderingHint(RenderingHints.KEY_FRACTIONALMETRICS,RenderingHints.VALUE_FRACTIONALMETRICS_ON);
        scale=Math.min(getWidth()/(double)MotionLab.WIDTH,getHeight()/(double)MotionLab.HEIGHT);
        ox=(getWidth()-scale*MotionLab.WIDTH)/2; oy=(getHeight()-scale*MotionLab.HEIGHT)/2;
        g.translate(ox,oy);g.scale(scale,scale);
        lab.advance(System.nanoTime());
        lab.render(this,mx,my);
        g.dispose();
    }

    @Override public void model(int x,int y,int w,int h,YsmAvatar.Surface surface) {
        if(rendered==null) rendered=new BufferedImage(surface.width(),surface.height(),BufferedImage.TYPE_INT_ARGB);
        rendered.setRGB(0,0,surface.width(),surface.height(),surface.colors(),0,surface.width());
        g.drawImage(rendered,x,y,w,h,null);
    }
    @Override public void quad(double x,double y,double ux,double uy,double vx,double vy,int color) {
        g.setColor(new Color(color,true));
        var face=new Path2D.Double();
        face.moveTo(x,y);face.lineTo(x+ux,y+uy);face.lineTo(x+ux+vx,y+uy+vy);face.lineTo(x+vx,y+vy);
        face.closePath();g.fill(face);
    }
    @Override public void text(String text,double x,double cy,double size,double max,int color,boolean center) {
        Font f=font.deriveFont(size>=11?Font.BOLD:Font.PLAIN,(float)size);
        double width=f.getStringBounds(text,g.getFontRenderContext()).getWidth();
        if (width>max) { f=f.deriveFont((float)(size*max/width));width=max; }
        g.setFont(f);
        g.setColor(new Color(color,true));
        var metrics=f.getLineMetrics(text,g.getFontRenderContext());
        g.drawString(text,(float)(center?x-width/2:x),(float)(cy+(metrics.getAscent()-metrics.getDescent())*.5));
    }
    @Override public void clip(int x,int y,int w,int h) { oldClip=g.getClip();g.clipRect(x,y,w,h); }
    @Override public void unclip() {g.setClip(oldClip);}

    private void snapshot(BufferedImage image,Path dir,String name) throws java.io.IOException {
        for(int i=0;i<12;i++)lab.advance(System.nanoTime());
        var graphics=image.createGraphics();
        try {paintComponent(graphics);} finally {graphics.dispose();}
        if(name!=null) ImageIO.write(image,"png",dir.resolve(name+".png").toFile());
    }
    public static void main(String[] args) throws Exception {
        language=initialLanguage();
        Texts.select(language);
        if(args.length==2 && args[0].equals("--languages")) {
            var dir=Files.createDirectories(Path.of(args[1]));
            var editor=new DesktopSimulator(()->{});
            editor.setSize(MotionLab.WIDTH*2,MotionLab.HEIGHT*2);
            var image=new BufferedImage(editor.getWidth(),editor.getHeight(),BufferedImage.TYPE_INT_RGB);
            editor.lab.down(26+654*.24,367,0);
            editor.lab.up();
            for(String code:Texts.LANGUAGES) {
                Texts.select(code);
                editor.font=uiFont(code);
                editor.lab.languageChanged();
                editor.snapshot(image,dir,code);
                editor.lab.down(150,20,0);
                editor.snapshot(image,dir,code+"-guide");
                editor.lab.key("escape");
            }
            return;
        }
        if (args.length==2 && args[0].equals("--preview")) {
            var dir=Files.createDirectories(Path.of(args[1]));
            var editor=new DesktopSimulator(()->{});
            editor.setSize(MotionLab.WIDTH*2,MotionLab.HEIGHT*2);
            var image=new BufferedImage(editor.getWidth(),editor.getHeight(),BufferedImage.TYPE_INT_RGB);
            for (MotionLibrary motion : MotionLibrary.values()) {
                editor.lab.choose(motion);
                editor.lab.down(26+654*.24,367,0);
                editor.lab.up();
                editor.snapshot(image,dir,motion.name());
            }
            editor.lab.choose(MotionLibrary.LOST);
            editor.lab.key("home");
            editor.snapshot(image,dir,null);
            editor.lab.down(650,434,0);
            editor.snapshot(image,dir,"REVIEW");
            editor.lab.down(150,20,0);
            editor.snapshot(image,dir,"MONITOR");
            editor.lab.down(265,68,0);
            editor.snapshot(image,dir,"GUIDE");
            editor.lab.key("escape");
            editor.lab.choose(MotionLibrary.STEPS);
            editor.lab.down(26+654*.24,367,0);editor.lab.up();
            editor.snapshot(image,dir,null);
            editor.lab.down(297,434,0);
            editor.snapshot(image,dir,"BODY");
            editor.lab.key("k");
            editor.lab.down(26+654*.74,367,0);editor.lab.up();
            editor.lab.key("k");
            editor.snapshot(image,dir,"KEYS");
            editor.lab.down(214,434,0);
            editor.lab.choose(MotionLibrary.STEPS);
            editor.lab.down(26+654*.24,367,0);editor.lab.up();
            if(editor.rendered!=null)editor.lab.down(305,20,0);
            editor.lab.down(570,60,0);editor.lab.down(570,60,0);
            editor.lab.down(610,120,0);
            editor.snapshot(image,dir,"LINKED");
            return;
        }
        SwingUtilities.invokeLater(()->{
            var window=new JFrame();
            var editor=new DesktopSimulator(window::dispose);
            editor.languageMenu(window);
            window.setDefaultCloseOperation(WindowConstants.DO_NOTHING_ON_CLOSE);
            window.addWindowListener(new WindowAdapter(){
                @Override public void windowClosing(WindowEvent e){editor.lab.escape();}
            });
            window.setContentPane(editor);
            window.pack();
            var area=GraphicsEnvironment.getLocalGraphicsEnvironment().getMaximumWindowBounds();
            window.setSize(Math.min(area.width,window.getWidth()),Math.min(area.height,window.getHeight()));
            window.setMinimumSize(new Dimension(790,520));
            window.setLocationRelativeTo(null);
            window.setVisible(true);
            editor.requestFocusInWindow();
        });
    }
}
