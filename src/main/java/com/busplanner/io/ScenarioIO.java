package com.busplanner.io;

import com.busplanner.model.*;
import com.busplanner.sim.Event;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * Đọc/ghi kịch bản dạng văn bản, mỗi dòng một lệnh (dễ viết tay, dễ đọc khi chấm bài).
 *
 * <pre>
 * # dòng chú thích
 * NAME demo-spec
 * MIN_TRANSFER 120                       (giây)
 * STOP A 2 3                             (tên, toạ độ ô x y)
 * TRIP T1 L1 1 A@08:05 B@08:10 D@08:25   (tên chuyến, tuyến, sức chứa, trạm@giờ ...)
 *      có thể ghi trạm@giờĐến-giờĐi, ví dụ B@08:10-08:11
 * FOOT A B 300                           (đi bộ một chiều A->B, giây)
 * FOOT2 A B 300                          (đi bộ hai chiều)
 * REQ R1 A D 08:00                       (tên, đi, đến, giờ sẵn sàng)
 * EVENT 08:06 DELAY T1 A 10              (lúc, trễ chuyến T1 từ trạm A thêm 10 phút)
 * EVENT 08:06 CLOSE D | EVENT 08:30 REOPEN D
 * EVENT 08:06 REQ R5 A E 08:10           (yêu cầu mới phát sinh)
 * MAP 30 30  +  ROW xxxxx (mỗi ô một chữ số hex = roadMask)   (tuỳ chọn, cho GUI)
 * LINEPATH L1 12 13 14 ...               (tuỳ chọn, dãy ô của tuyến để GUI vẽ)
 * </pre>
 */
public final class ScenarioIO {
    private ScenarioIO() {}

    public static Scenario load(Path file) throws IOException {
        return parse(file.getFileName().toString(), Files.readAllLines(file, StandardCharsets.UTF_8));
    }

    public static Scenario parse(String defaultName, List<String> lines) {
        Network net = new Network();
        String name = defaultName;
        List<String[]> deferred = new ArrayList<>();   // REQ/EVENT đọc sau khi đã có đủ trạm/chuyến
        List<Integer> deferredLine = new ArrayList<>(); // số dòng tương ứng, để báo lỗi chính xác
        int mapW = 0, mapH = 0;
        List<String> rows = new ArrayList<>();
        int lineNo = 0;
        try {
            for (String raw : lines) {
                lineNo++;
                String line = raw.strip();
                if (line.isEmpty() || line.startsWith("#")) continue;
                String[] tok = line.split("\\s+");
                switch (tok[0].toUpperCase()) {
                    case "NAME": name = line.substring(4).strip(); break;
                    case "MIN_TRANSFER": net.minTransfer = Integer.parseInt(tok[1]); break;
                    case "STOP": net.addStop(tok[1], Integer.parseInt(tok[2]), Integer.parseInt(tok[3])); break;
                    case "TRIP": parseTrip(net, tok); break;
                    case "FOOT":
                        net.addFootpath(net.stopByName(tok[1]).id, net.stopByName(tok[2]).id, Integer.parseInt(tok[3]));
                        break;
                    case "FOOT2": {
                        int a = net.stopByName(tok[1]).id, b = net.stopByName(tok[2]).id, s = Integer.parseInt(tok[3]);
                        net.addFootpath(a, b, s);
                        net.addFootpath(b, a, s);
                        break;
                    }
                    case "MAP": mapW = Integer.parseInt(tok[1]); mapH = Integer.parseInt(tok[2]); break;
                    case "ROW": rows.add(tok[1]); break;
                    case "LINEPATH": {
                        int[] cells = new int[tok.length - 2];
                        for (int i = 2; i < tok.length; i++) cells[i - 2] = Integer.parseInt(tok[i]);
                        net.linePaths.put(tok[1], cells);
                        break;
                    }
                    case "REQ": case "EVENT": deferred.add(tok); deferredLine.add(lineNo); break;
                    default: throw new IllegalArgumentException("lệnh không hiểu: " + tok[0]);
                }
            }
        } catch (RuntimeException e) {
            throw new IllegalArgumentException("Lỗi ở dòng " + lineNo + ": " + e.getMessage(), e);
        }
        if (mapW > 0) {
            if (rows.size() != mapH) throw new IllegalArgumentException("MAP khai báo " + mapH + " hàng nhưng có " + rows.size() + " ROW");
            int[] mask = new int[mapW * mapH];
            for (int y = 0; y < mapH; y++)
                for (int x = 0; x < mapW; x++) mask[y * mapW + x] = Character.digit(rows.get(y).charAt(x), 16);
            net.map = new CityMap(mapW, mapH, mask);
        }
        net.rebuildConnections();

        Scenario sc = new Scenario(name, net);
        for (int i = 0; i < deferred.size(); i++) {
            String[] tok = deferred.get(i);
            try {
                if (tok[0].equalsIgnoreCase("REQ")) sc.requests.add(parseReq(net, tok, 1, sc.requests.size()));
                else sc.events.add(parseEvent(net, tok, sc));
            } catch (RuntimeException e) {
                throw new IllegalArgumentException("Lỗi ở dòng " + deferredLine.get(i) + ": " + e.getMessage(), e);
            }
        }
        return sc;
    }

    private static void parseTrip(Network net, String[] tok) {
        String tripName = tok[1], line = tok[2];
        int cap = Integer.parseInt(tok[3]);
        int n = tok.length - 4;
        int[] stops = new int[n], arr = new int[n], dep = new int[n];
        for (int i = 0; i < n; i++) {
            String[] sp = tok[4 + i].split("@");
            stops[i] = net.stopByName(sp[0]).id;
            String[] times = sp[1].split("-");
            arr[i] = Time.parse(times[0]);
            dep[i] = times.length > 1 ? Time.parse(times[1]) : arr[i];
        }
        net.addTrip(tripName, line, cap, stops, arr, dep);
    }

    private static Request parseReq(Network net, String[] tok, int start, int id) {
        return new Request(id, tok[start], net.stopByName(tok[start + 1]).id,
                net.stopByName(tok[start + 2]).id, Time.parse(tok[start + 3]));
    }

    private static Event parseEvent(Network net, String[] tok, Scenario sc) {
        int time = Time.parse(tok[1]);
        switch (tok[2].toUpperCase()) {
            case "DELAY": {
                Trip t = net.tripByName(tok[3]);
                int idx = t.indexOf(net.stopByName(tok[4]).id);
                if (idx < 0) throw new IllegalArgumentException("Chuyến " + t.name + " không đi qua " + tok[4]);
                return Event.delay(time, t.id, idx, Integer.parseInt(tok[5]) * 60);
            }
            case "CLOSE": return Event.closeStop(time, net.stopByName(tok[3]).id);
            case "REOPEN": return Event.reopenStop(time, net.stopByName(tok[3]).id);
            case "REQ": {
                int id = sc.requests.size() + 1000 + sc.events.size();
                return Event.newRequest(time, parseReq(net, tok, 3, id));
            }
            default: throw new IllegalArgumentException("sự kiện không hiểu: " + tok[2]);
        }
    }

    /** Ghi mạng lưới (+ bản đồ nếu có) + yêu cầu ra file văn bản. Sự kiện không được ghi. */
    public static void save(Scenario sc, Path file) throws IOException {
        Network net = sc.network;
        StringBuilder sb = new StringBuilder();
        sb.append("# BusSeatPlanner scenario — sinh tự động, có thể sửa tay\n");
        sb.append("NAME ").append(sc.name).append('\n');
        sb.append("MIN_TRANSFER ").append(net.minTransfer).append('\n');
        if (net.map != null) {
            CityMap m = net.map;
            sb.append("MAP ").append(m.width).append(' ').append(m.height).append('\n');
            for (int y = 0; y < m.height; y++) {
                sb.append("ROW ");
                for (int x = 0; x < m.width; x++) sb.append(Character.forDigit(m.roadMask[m.idx(x, y)], 16));
                sb.append('\n');
            }
        }
        for (Map.Entry<String, int[]> e : net.linePaths.entrySet()) {
            sb.append("LINEPATH ").append(e.getKey());
            for (int c : e.getValue()) sb.append(' ').append(c);
            sb.append('\n');
        }
        for (Stop s : net.stops) sb.append("STOP ").append(s.name).append(' ').append(s.x).append(' ').append(s.y).append('\n');
        for (Trip t : net.trips) {
            sb.append("TRIP ").append(t.name).append(' ').append(t.line).append(' ').append(t.capacity);
            for (int i = 0; i < t.stopCount(); i++) {
                sb.append(' ').append(net.stop(t.stops[i]).name).append('@').append(fmtSec(t.arr[i]));
                if (t.dep[i] != t.arr[i]) sb.append('-').append(fmtSec(t.dep[i]));
            }
            sb.append('\n');
        }
        for (List<Footpath> fs : net.footpathsFrom)
            for (Footpath f : fs)
                sb.append("FOOT ").append(net.stop(f.from).name).append(' ').append(net.stop(f.to).name)
                        .append(' ').append(f.seconds).append('\n');
        for (Request r : sc.requests)
            sb.append("REQ ").append(r.name).append(' ').append(net.stop(r.origin).name).append(' ')
                    .append(net.stop(r.dest).name).append(' ').append(fmtSec(r.earliestDep)).append('\n');
        Files.writeString(file, sb.toString(), StandardCharsets.UTF_8);
    }

    /** Luôn ghi đủ HH:MM:SS để không mất giây khi đọc lại. */
    private static String fmtSec(int s) {
        return String.format("%02d:%02d:%02d", s / 3600, (s % 3600) / 60, s % 60);
    }
}
