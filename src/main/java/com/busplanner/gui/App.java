package com.busplanner.gui;

import javax.swing.*;
import java.awt.*;
import java.awt.image.BufferedImage;
import java.io.File;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * Điểm khởi động GUI.
 *
 * Chạy bình thường: không tham số (thư mục kịch bản mặc định là ./scenarios).
 *
 * Chế độ kịch bản tự động (dùng để chụp ảnh cho báo cáo / kiểm thử giao diện), ví dụ:
 *   --load demo_spec.txt --planner FIFO --run --select 0 --tab 1 --screenshot docs/img/spec.png
 * Các lệnh được thực hiện theo thứ tự:
 *   --dir PATH            thư mục kịch bản
 *   --load FILE           nạp kịch bản trong thư mục
 *   --generate SEED STOPS CAP REQ [late]   sinh thành phố WFC
 *   --planner NAME        FIFO | Hardest | BB
 *   --ledger NAME         array | tree
 *   --run                 lập kế hoạch
 *   --compare             so sánh 3 planner
 *   --next                áp dụng sự kiện kế tiếp của kịch bản
 *   --select N            chọn khách thứ N (theo thứ tự trong bảng)
 *   --tab N               mở tab N (0..3)
 *   --screenshot FILE     chụp cửa sổ ra PNG
 *   --exit                thoát
 */
public final class App {
    private App() {}

    public static void main(String[] args) throws Exception {
        com.busplanner.app.Console.useUtf8();
        System.setProperty("awt.useSystemAAFontSettings", "on");
        try { UIManager.setLookAndFeel(UIManager.getSystemLookAndFeelClassName()); } catch (Exception ignored) { }
        List<String> a = new ArrayList<>(Arrays.asList(args));
        Path dir = findScenarioDir();
        int di = a.indexOf("--dir");
        if (di >= 0) dir = Path.of(a.get(di + 1));
        Path scenarioDir = dir;
        SwingUtilities.invokeAndWait(() -> {
            MainWindow w = new MainWindow(scenarioDir);
            w.setVisible(true);
            if (a.isEmpty()) w.loadFile("demo_spec.txt");
            instance = w;
        });
        if (!a.isEmpty()) runScript(instance, a);
    }

    private static MainWindow instance;

    /**
     * Tìm thư mục "scenarios": trước hết ở thư mục đang chạy; nếu không có (ví dụ bấm đúp file jar trên Mac,
     * thư mục làm việc là thư mục home) thì tìm cạnh file jar và ở thư mục cha của nó (dist/../scenarios).
     */
    static Path findScenarioDir() {
        Path cwd = Path.of("scenarios");
        if (Files.isDirectory(cwd)) return cwd;
        try {
            Path code = Path.of(App.class.getProtectionDomain().getCodeSource().getLocation().toURI());
            for (Path p = code; p != null; p = p.getParent()) {
                Path cand = p.resolve("scenarios");
                if (Files.isDirectory(cand)) return cand;
            }
        } catch (Exception ignored) { /* không xác định được vị trí jar -> dùng mặc định */ }
        return cwd;
    }

    private static void runScript(MainWindow w, List<String> a) throws Exception {
        for (int i = 0; i < a.size(); i++) {
            String cmd = a.get(i);
            final int k = i;
            switch (cmd) {
                case "--dir": i++; break;
                case "--load": { String f = a.get(++i); on(() -> w.loadFile(f)); break; }
                case "--generate": {
                    int seed = Integer.parseInt(a.get(++i)), stops = Integer.parseInt(a.get(++i)),
                            cap = Integer.parseInt(a.get(++i)), req = Integer.parseInt(a.get(++i));
                    boolean late = i + 1 < a.size() && a.get(i + 1).equals("late");
                    if (late) i++;
                    on(() -> {
                        w.seedSp.setValue(seed); w.stopsSp.setValue(stops); w.capSp.setValue(cap); w.reqSp.setValue(req);
                        w.windowBox.setSelectedIndex(late ? 1 : 0);
                        w.generate();
                    });
                    break;
                }
                case "--planner": {
                    String p = a.get(++i);
                    on(() -> w.plannerBox.setSelectedIndex(p.startsWith("H") ? 1 : p.startsWith("B") ? 2 : 0));
                    break;
                }
                case "--ledger": { String l = a.get(++i); on(() -> w.ledgerBox.setSelectedIndex(l.startsWith("t") ? 1 : 0)); break; }
                case "--run": on(() -> w.st.run((String) w.plannerBox.getSelectedItem(), (String) w.ledgerBox.getSelectedItem())); break;
                case "--compare": on(() -> w.st.compare((String) w.ledgerBox.getSelectedItem())); break;
                case "--next": on(w.st::nextScenarioEvent); break;
                case "--select": {
                    int n = Integer.parseInt(a.get(++i));
                    on(() -> { if (n < w.st.bookings().size()) w.select(w.st.bookings().get(n).request.id); });
                    break;
                }
                case "--tab": { int t = Integer.parseInt(a.get(++i)); on(() -> w.tabs.setSelectedIndex(t)); break; }
                case "--screenshot": { String f = a.get(++i); Thread.sleep(400); on(() -> shot(w, f)); break; }
                case "--exit": on(() -> System.exit(0)); break;
                default: System.err.println("Bỏ qua tham số không hiểu: " + a.get(k));
            }
        }
    }

    private static void on(Runnable r) throws Exception { SwingUtilities.invokeAndWait(r); }

    private static void shot(Component c, String file) {
        try {
            BufferedImage img = new BufferedImage(c.getWidth(), c.getHeight(), BufferedImage.TYPE_INT_RGB);
            Graphics2D g = img.createGraphics();
            c.paintAll(g);
            g.dispose();
            Path p = Path.of(file);
            if (p.getParent() != null) Files.createDirectories(p.getParent());
            javax.imageio.ImageIO.write(img, "png", new File(file));
            System.out.println("Đã chụp " + file);
        } catch (Exception e) { throw new RuntimeException(e); }
    }
}
