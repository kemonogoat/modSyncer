package com.modsyncer.ui;

import com.modsyncer.Entry;
import com.modsyncer.client.Addr;
import com.modsyncer.client.Syncer;

import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.JButton;
import javax.swing.JCheckBox;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JProgressBar;
import javax.swing.JScrollPane;
import javax.swing.SwingUtilities;
import javax.swing.UIManager;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Component;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Font;
import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;
import java.io.File;
import java.net.InetSocketAddress;
import java.nio.charset.Charset;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Ventana de modSyncer (proceso aparte). Código de salida: 0 seguir, 2 reiniciar Minecraft, 3 cerrarlo.
 * Argumentos: carpeta del juego, se-puede-reiniciar (1/0), pid de Minecraft, y pares nombre/dirección.
 */
public final class Dialog {
    private static final Color BG = new Color(0x18, 0x18, 0x18), FG = new Color(0xdd, 0xdd, 0xdd), DIM = new Color(0x99, 0x99, 0x99), ACCENT = new Color(0x86, 0xcf, 0x5a);

    static final class Srv {
        String name, ip;
        InetSocketAddress addr;
        Syncer.Plan plan;
        final Map<Entry, JCheckBox> boxes = new LinkedHashMap<>();
    }

    private static File game;
    private static boolean canRestart;
    private static long pid;
    private static JFrame frame;

    public static void main(String[] args) throws Exception {
        game = new File(args[0]);
        canRestart = args[1].equals("1");
        pid = Long.parseLong(args[2]);
        List<Srv> list = new ArrayList<>();
        for (int i = 3; i + 1 < args.length; i += 2) {
            Srv s = new Srv();
            s.name = args[i];
            s.ip = args[i + 1];
            try {
                s.addr = Addr.resolve(s.ip);
                s.plan = Syncer.plan(game, Syncer.list(s.addr, 3000));
                if (Syncer.needsAction(game, s.ip, s.plan)) list.add(s);
            } catch (Exception ignored) {
            }
        }
        if (list.isEmpty()) System.exit(0);
        try {
            UIManager.setLookAndFeel(UIManager.getCrossPlatformLookAndFeelClassName());
        } catch (Exception ignored) {
        }
        SwingUtilities.invokeAndWait(() -> choose(list));
    }

    private static JLabel label(String t, Color c, boolean bold) {
        JLabel l = new JLabel(t);
        l.setForeground(c);
        if (bold) l.setFont(l.getFont().deriveFont(Font.BOLD, l.getFont().getSize() + 2f));
        l.setAlignmentX(Component.LEFT_ALIGNMENT);
        return l;
    }

    private static JPanel column() {
        JPanel p = new JPanel();
        p.setLayout(new BoxLayout(p, BoxLayout.Y_AXIS));
        p.setBackground(BG);
        p.setAlignmentX(Component.LEFT_ALIGNMENT);
        return p;
    }

    private static JPanel buttons(JButton... bs) {
        JPanel p = new JPanel(new FlowLayout(FlowLayout.RIGHT));
        p.setBackground(BG);
        for (JButton b : bs) p.add(b);
        return p;
    }

    private static void show(JPanel body, JPanel btns) {
        if (frame == null) {
            frame = new JFrame("modSyncer");
            frame.setDefaultCloseOperation(JFrame.DO_NOTHING_ON_CLOSE);
            frame.addWindowListener(new WindowAdapter() {
                @Override
                public void windowClosing(WindowEvent e) {
                    System.exit(0);
                }
            });
        }
        JPanel root = new JPanel(new BorderLayout());
        root.setBackground(BG);
        root.setBorder(BorderFactory.createEmptyBorder(14, 16, 10, 16));
        JScrollPane sp = new JScrollPane(body);
        sp.setBorder(null);
        sp.getViewport().setBackground(BG);
        root.add(sp, BorderLayout.CENTER);
        root.add(btns, BorderLayout.SOUTH);
        frame.setContentPane(root);
        frame.setSize(new Dimension(560, Math.min(620, 160 + body.getPreferredSize().height)));
        frame.setLocationRelativeTo(null);
        frame.setVisible(true);
        frame.toFront();
    }

    private static String pretty(Entry e) {
        return (e.kind.equals("resourcepack") ? "[pack] " : "") + e.name.replace(".jar", "").replace(".zip", "");
    }

    private static void choose(List<Srv> list) {
        JPanel body = column();
        body.add(label("Servidores con modSyncer", ACCENT, true));
        body.add(Box.createVerticalStrut(8));
        for (Srv s : list) {
            Set<String> skip = Syncer.skipped(game, s.ip);
            body.add(label(s.name + "   (" + s.ip + ")", FG, true));
            if (s.plan.required.isEmpty()) {
                body.add(label("Tienes todos los mods obligatorios.", DIM, false));
            } else {
                StringBuilder sb = new StringBuilder();
                for (int i = 0; i < Math.min(4, s.plan.required.size()); i++) sb.append(i > 0 ? ", " : "").append(pretty(s.plan.required.get(i)));
                if (s.plan.required.size() > 4) sb.append(" y ").append(s.plan.required.size() - 4).append(" más");
                body.add(label(s.plan.required.size() + " obligatorio(s), se descargan sí o sí: " + sb, FG, false));
            }
            boolean any = false;
            for (Entry e : s.plan.optional) {
                if (skip.contains(e.name)) continue;
                if (!any) {
                    body.add(Box.createVerticalStrut(4));
                    body.add(label("Opcionales (minimapas, shaders, cosméticos, resourcepacks):", DIM, false));
                    any = true;
                }
                JCheckBox cb = new JCheckBox(pretty(e));
                cb.setBackground(BG);
                cb.setForeground(FG);
                cb.setAlignmentX(Component.LEFT_ALIGNMENT);
                s.boxes.put(e, cb);
                body.add(cb);
            }
            body.add(Box.createVerticalStrut(12));
        }
        JButton go = new JButton("Descargar"), later = new JButton("Ahora no");
        later.addActionListener(a -> {
            for (Srv s : list) remember(s);
            System.exit(0);
        });
        go.addActionListener(a -> download(list));
        show(body, buttons(later, go));
    }

    /** Los opcionales sin marcar no se vuelven a preguntar para ese servidor. */
    private static void remember(Srv s) {
        Set<String> declined = new HashSet<>(Syncer.skipped(game, s.ip));
        for (Map.Entry<Entry, JCheckBox> b : s.boxes.entrySet()) {
            if (b.getValue().isSelected()) declined.remove(b.getKey().name);
            else declined.add(b.getKey().name);
        }
        Syncer.saveSkipped(game, s.ip, declined);
    }

    private static void download(List<Srv> list) {
        JPanel body = column();
        JLabel what = label("Descargando…", FG, false);
        JProgressBar bar = new JProgressBar(0, 1000);
        bar.setAlignmentX(Component.LEFT_ALIGNMENT);
        body.add(label("modSyncer", ACCENT, true));
        body.add(Box.createVerticalStrut(10));
        body.add(what);
        body.add(Box.createVerticalStrut(6));
        body.add(bar);
        show(body, buttons());
        new Thread(() -> {
            List<String> mods = new ArrayList<>(), packs = new ArrayList<>(), left = new ArrayList<>(), errors = new ArrayList<>();
            for (Srv s : list) {
                remember(s);
                List<Entry> todo = new ArrayList<>(s.plan.required);
                for (Map.Entry<Entry, JCheckBox> b : s.boxes.entrySet()) if (b.getValue().isSelected()) todo.add(b.getKey());
                if (todo.isEmpty()) continue;
                try {
                    Syncer.Result r = Syncer.sync(game, s.addr, todo, (n, d, t) -> SwingUtilities.invokeLater(() -> {
                        what.setText(n + "   " + (d >> 10) + " / " + (t >> 10) + " KB");
                        bar.setValue(t > 0 ? (int) (1000 * d / t) : 0);
                    }));
                    mods.addAll(r.mods);
                    packs.addAll(r.packs);
                    left.addAll(r.leftovers);
                } catch (Exception e) {
                    errors.add(s.name + ": " + e.getMessage());
                }
            }
            deleteLater(left);
            enablePacks(packs);
            SwingUtilities.invokeLater(() -> done(mods, packs, errors));
        }, "modSyncer-download").start();
    }

    private static void done(List<String> mods, List<String> packs, List<String> errors) {
        JPanel body = column();
        body.add(label("modSyncer", ACCENT, true));
        body.add(Box.createVerticalStrut(10));
        for (String e : errors) body.add(label("Error: " + e, new Color(0xe0, 0x6c, 0x5f), false));
        if (!packs.isEmpty()) body.add(label(packs.size() + " resourcepack(s) listos (activados en Opciones → Paquetes de recursos).", FG, false));
        if (mods.isEmpty()) {
            if (errors.isEmpty() && packs.isEmpty()) System.exit(0);
            JButton ok = new JButton("Seguir");
            ok.addActionListener(a -> System.exit(0));
            show(body, buttons(ok));
            return;
        }
        body.add(label("Se instalaron " + mods.size() + " mod(s). Minecraft tiene que reiniciarse para cargarlos.", FG, false));
        List<JButton> bs = new ArrayList<>();
        JButton keep = new JButton("Seguir sin ellos");
        keep.addActionListener(a -> System.exit(0));
        bs.add(keep);
        JButton close = new JButton("Cerrar Minecraft");
        close.addActionListener(a -> System.exit(3));
        bs.add(close);
        if (canRestart) {
            JButton restart = new JButton("Reiniciar Minecraft");
            restart.addActionListener(a -> System.exit(2));
            bs.add(restart);
        }
        show(body, buttons(bs.toArray(new JButton[0])));
    }

    /** Windows no deja borrar un jar que Minecraft tiene abierto: se borra cuando el juego se cierra. */
    private static void deleteLater(List<String> files) {
        if (files.isEmpty() || pid <= 0) return;
        StringBuilder sb = new StringBuilder("Wait-Process -Id " + pid + " -ErrorAction SilentlyContinue; ");
        for (String f : files) sb.append("Remove-Item -LiteralPath '").append(f.replace("'", "''")).append("' -Force -ErrorAction SilentlyContinue; ");
        try {
            new ProcessBuilder("powershell", "-NoProfile", "-WindowStyle", "Hidden", "-Command", sb.toString()).start();
        } catch (Exception ignored) {
        }
    }

    /** Añade los packs a options.txt (lo lee Minecraft al abrir). */
    private static void enablePacks(List<String> packs) {
        if (packs.isEmpty()) return;
        File f = new File(game, "options.txt");
        Charset utf8 = Charset.forName("UTF-8");
        try {
            List<String> lines = f.isFile() ? new ArrayList<>(Files.readAllLines(f.toPath(), utf8)) : new ArrayList<String>();
            boolean modern = true;
            for (String l : lines) if (l.startsWith("version:")) modern = Integer.parseInt(l.substring(8).trim()) >= 1444;
            int idx = -1;
            for (int i = 0; i < lines.size(); i++) if (lines.get(i).startsWith("resourcePacks:")) idx = i;
            String cur = idx >= 0 ? lines.get(idx).substring("resourcePacks:".length()).trim() : (modern ? "[\"vanilla\"]" : "[]");
            String inner = cur.replaceAll("^\\[|\\]$", "").trim();
            StringBuilder sb = new StringBuilder(inner);
            for (String p : packs) {
                String id = "\"" + (modern ? "file/" : "") + p + "\"";
                if (inner.contains(id)) continue;
                if (sb.length() > 0) sb.append(',');
                sb.append(id);
            }
            String line = "resourcePacks:[" + sb + "]";
            if (idx >= 0) lines.set(idx, line);
            else lines.add(line);
            Files.write(f.toPath(), lines, utf8);
        } catch (Exception ignored) {
        }
    }
}
