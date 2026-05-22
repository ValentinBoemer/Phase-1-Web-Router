import java.io.*;
import java.util.*;

/**
 * Testprogramm fuer Phase I Aufgabe 2: SRTM-Hoeheninterpolation.
 *
 * Prueft drei Dinge unabhaengig voneinander:
 *
 *   1. HEIGHT-TEST  (.height Datei)
 *      Vergleicht die per SRTM interpolierten Knotenhoehen gegen
 *      Referenzwerte. Format: <nodeId> <height_in_cm>
 *
 *   2. DISTANCE-TEST (.que + .sol Datei, nur weight=1.0, also reine Distanz)
 *      Prueft ob Dijkstra mit weight=1.0 die richtigen Distanzen liefert.
 *      (Sobald Dijkstra implementiert ist.)
 *
 *   3. COMBINED-TEST (.que + .sol Datei, beliebiges weight)
 *      Prueft Dijkstra mit kombinierter Hoehen+Distanz-Metrik.
 *      Leichte Abweichungen sind erlaubt (unterschiedliche Interpolation).
 *
 * Verwendung:
 *   java TestBench --graph <graph.fmi> --srtm <srtm_ordner>
 *                  [--height <file.height>]
 *                  [--que <file.que> --sol <file.sol>]
 *
 * Beispiel:
 *   java TestBench --graph tue-bicycle.fmi \
 *                  --srtm D:\srtm\srtm_and_readme\srtm \
 *                  --height tue-bicycle.height \
 *                  --que tue-bicycle.que --sol tue-bicycle.sol
 */
public class TestBench {

    // Toleranz fuer Knotenhoehen (SRTM-Rohdaten in ganzen Metern -> Rundung
    // bei Interpolation moeglich). 200 cm = 2 m ist grosszuegig aber fair.
    private static final int HEIGHT_TOLERANCE_CM = 200;

    // Toleranz fuer kombinierte Dijkstra-Kosten (Hoehenanteil variiert je
    // nach Interpolationsimplementierung). 1% Abweichung erlaubt.
    private static final double COMBINED_TOLERANCE_PERCENT = 1.0;

    public static void main(String[] args) throws IOException {
        String graphPath  = null;
        String srtmPath   = null;
        String heightPath = null;
        String quePath    = null;
        String solPath    = null;

        for (int i = 0; i < args.length; i++) {
            switch (args[i]) {
                case "--graph":  graphPath  = args[++i]; break;
                case "--srtm":   srtmPath   = args[++i]; break;
                case "--height": heightPath = args[++i]; break;
                case "--que":    quePath    = args[++i]; break;
                case "--sol":    solPath    = args[++i]; break;
                default:
                    System.err.println("Unbekanntes Argument: " + args[i]);
                    printUsage(); System.exit(1);
            }
        }
        if (graphPath == null || srtmPath == null) { printUsage(); System.exit(1); }

        System.out.println("╔══════════════════════════════════════╗");
        System.out.println("║         Phase I Testprogramm         ║");
        System.out.println("╚══════════════════════════════════════╝");

        // ── 1. Graph einlesen ────────────────────────────────────────────────
        System.out.println("\n[1/3] Graph einlesen: " + graphPath);
        long t0 = System.currentTimeMillis();
        Graph graph = Graph.readFromFile(graphPath);
        System.out.printf("      n=%,d  m=%,d  (%,d ms)%n",
                graph.getNodeCount(), graph.getEdgeCount(),
                System.currentTimeMillis() - t0);

        // ── 2. SRTM-Hoehen zuweisen ──────────────────────────────────────────
        System.out.println("\n[2/3] SRTM-Hoeheninterpolation: " + srtmPath);
        long t1 = System.currentTimeMillis();
        SrtmLoader loader = new SrtmLoader(srtmPath);

        // SrtmLoader.assignHeights setzt edgeHeight; wir brauchen hier auch
        // die Knotenhoehen fuer den HEIGHT-TEST -> getNodeHeightsCm()
        int[] nodeHeightsCm = loader.assignHeights(graph);
        System.out.printf("      Fertig (%,d ms)%n", System.currentTimeMillis() - t1);

        boolean allOk = true;

        // ── 3a. HEIGHT-TEST ──────────────────────────────────────────────────
        if (heightPath != null) {
            System.out.println("\n[3/3] HEIGHT-TEST: " + heightPath);
            allOk &= runHeightTest(heightPath, nodeHeightsCm, graph.getNodeCount());
        }

        // ── 3b. QUE/SOL-TEST (Dijkstra) ─────────────────────────────────────
        if (quePath != null && solPath != null) {
            System.out.println("\n[3/3] DIJKSTRA-TEST: " + quePath);
            Dijkstra dijkstra = new Dijkstra(graph);
            allOk &= runDijkstraTest(quePath, solPath, dijkstra);
        }

        System.out.println("\n" + "─".repeat(42));
        if (allOk) {
            System.out.println("✓  ALLE TESTS BESTANDEN");
        } else {
            System.out.println("✗  MINDESTENS EIN TEST FEHLGESCHLAGEN");
            System.exit(1);
        }
    }

    // -------------------------------------------------------------------------
    // HEIGHT-TEST
    // -------------------------------------------------------------------------

    private static boolean runHeightTest(String heightPath, int[] nodeHeightsCm,
                                         int nodeCount) throws IOException {
        List<int[]> cases = loadHeightFile(heightPath);
        System.out.printf("      %,d Referenzwerte geladen%n", cases.size());
        System.out.printf("      Toleranz: ±%d cm%n", HEIGHT_TOLERANCE_CM);

        int passed = 0, failed = 0, skipped = 0;
        int maxError = 0;
        long sumError = 0;
        List<String> failures = new ArrayList<>();

        for (int[] tc : cases) {
            int nodeId   = tc[0];
            int expected = tc[1];

            if (nodeId < 0 || nodeId >= nodeCount) {
                skipped++;
                continue;
            }

            int computed = nodeHeightsCm[nodeId];
            int error    = Math.abs(computed - expected);
            sumError += error;
            maxError  = Math.max(maxError, error);

            if (error <= HEIGHT_TOLERANCE_CM) {
                passed++;
            } else {
                failed++;
                if (failures.size() < 15) {
                    failures.add(String.format(
                            "  nodeId %8d  erwartet=%6d cm  berechnet=%6d cm  diff=%d cm" +
                                    "  (%.1f m vs %.1f m)",
                            nodeId, expected, computed, error,
                            expected / 100.0, computed / 100.0));
                }
            }
        }

        int total = passed + failed;
        System.out.printf("%n      Ergebnis: %,d / %,d bestanden", passed, total);
        if (skipped > 0) System.out.printf("  (%d uebersprungen)", skipped);
        System.out.println();
        if (total > 0) {
            System.out.printf("      Ø Fehler: %.1f cm   Max Fehler: %,d cm%n",
                    (double) sumError / total, maxError);
        }

        if (!failures.isEmpty()) {
            System.out.printf("%n      Erste %d Fehler:%n", failures.size());
            failures.forEach(System.out::println);
            if (failed > failures.size())
                System.out.printf("      ... und %d weitere%n", failed - failures.size());
        }

        if (failed == 0) {
            System.out.println("\n      ✓ HEIGHT-TEST BESTANDEN");
            return true;
        } else {
            System.out.printf("%n      ✗ HEIGHT-TEST FEHLGESCHLAGEN (%,d Fehler)%n", failed);
            return false;
        }
    }

    // -------------------------------------------------------------------------
    // DIJKSTRA-TEST
    // -------------------------------------------------------------------------

    private static boolean runDijkstraTest(String quePath, String solPath,
                                           Dijkstra dijkstra) throws IOException {
        // Referenzloesungen laden
        List<Double> expected = new ArrayList<>();
        try (BufferedReader br = new BufferedReader(new FileReader(solPath))) {
            String line;
            while ((line = br.readLine()) != null) {
                line = line.trim();
                if (!line.isEmpty()) expected.add(Double.parseDouble(line));
            }
        }

        // Queries laden
        List<int[]>    srcTrg  = new ArrayList<>();
        List<Double>   weights = new ArrayList<>();
        try (BufferedReader br = new BufferedReader(new FileReader(quePath))) {
            String line;
            while ((line = br.readLine()) != null) {
                line = line.trim();
                if (line.isEmpty()) continue;
                String[] p = line.split("\\s+");
                srcTrg.add(new int[]{Integer.parseInt(p[0]), Integer.parseInt(p[1])});
                weights.add(Double.parseDouble(p[2]));
            }
        }

        System.out.printf("      %,d Queries geladen%n", srcTrg.size());

        int passed = 0, failed = 0, unreachable = 0;
        int kuerzer = 0, laenger = 0;
        double sumAbsDiff = 0, sumSignedDiff = 0;
        double maxDiff = 0;
        long totalMs = 0;
        List<String> failures = new ArrayList<>();

        for (int i = 0; i < srcTrg.size(); i++) {
            int src       = srcTrg.get(i)[0];
            int trg       = srcTrg.get(i)[1];
            double weight = weights.get(i);
            double exp    = expected.get(i);

            long t = System.currentTimeMillis();
            double computed = dijkstra.oneToOne(src, trg, weight);
            totalMs += System.currentTimeMillis() - t;

            // Nicht erreichbar -> separat zaehlen, nicht in Statistik
            if (computed < 0) {
                unreachable++;
                failed++;
                if (failures.size() < 10) {
                    failures.add(String.format(
                            "  Query %d: src=%d trg=%d w=%.4f  erwartet=%.1f  NICHT ERREICHBAR",
                            i, src, trg, weight, exp));
                }
                continue;
            }

            double signedDiff = computed - exp;
            double absDiff    = Math.abs(signedDiff);
            sumAbsDiff    += absDiff;
            sumSignedDiff += signedDiff;
            maxDiff = Math.max(maxDiff, absDiff);
            if      (signedDiff < -0.5) kuerzer++;
            else if (signedDiff >  0.5) laenger++;

            double tol = (weight == 1.0) ? 0.5 : Math.max(0.5, exp * 0.01);
            if (absDiff <= tol) {
                passed++;
            } else {
                failed++;
                if (failures.size() < 10) {
                    String richtung = signedDiff < 0 ? "KUERZER" : "LAENGER";
                    failures.add(String.format(
                            "  Query %d: src=%d trg=%d w=%.4f  erwartet=%.1f  berechnet=%.1f" +
                                    "  diff=%+.1f (%s)",
                            i, src, trg, weight, exp, computed, signedDiff, richtung));
                }
            }
        }

        int total    = srcTrg.size();
        int reachable = total - unreachable;
        System.out.printf("      Ergebnis:         %,d / %,d bestanden%n", passed, total);
        if (unreachable > 0)
            System.out.printf("      Nicht erreichbar: %,d%n", unreachable);
        System.out.printf("      Kuerzer:          %,d  (berechnet < erwartet)%n", kuerzer);
        System.out.printf("      Laenger:          %,d  (berechnet > erwartet)%n", laenger);
        if (reachable > 0) {
            System.out.printf("      Ø |Differenz|:    %.1f%n", sumAbsDiff / reachable);
            System.out.printf("      Ø Differenz:      %+.1f  (negativ = Tendenz kuerzer)%n",
                    sumSignedDiff / reachable);
            System.out.printf("      Max |Differenz|:  %.1f%n", maxDiff);
        }
        System.out.printf("      Gesamt-Laufzeit:  %,d ms  (Ø %.1f ms/Query)%n",
                totalMs, (double) totalMs / total);

        if (!failures.isEmpty()) {
            System.out.printf("%n      Erste Fehler:%n");
            failures.forEach(System.out::println);
            if (failed > failures.size())
                System.out.printf("      ... und %d weitere%n", failed - failures.size());
        }

        if (failed == 0) {
            System.out.println("\n      ✓ DIJKSTRA-TEST BESTANDEN");
            return true;
        } else {
            System.out.printf("%n      ✗ DIJKSTRA-TEST FEHLGESCHLAGEN (%,d Fehler)%n", failed);
            return false;
        }
    }

    // -------------------------------------------------------------------------
    // Hilfsmethoden
    // -------------------------------------------------------------------------

    private static List<int[]> loadHeightFile(String path) throws IOException {
        List<int[]> result = new ArrayList<>();
        try (BufferedReader br = new BufferedReader(new FileReader(path))) {
            String line;
            while ((line = br.readLine()) != null) {
                line = line.trim();
                if (line.isEmpty()) continue;
                String[] p = line.split("\\s+");
                result.add(new int[]{Integer.parseInt(p[0]), Integer.parseInt(p[1])});
            }
        }
        return result;
    }

    private static void printUsage() {
        System.out.println(
                "Verwendung: java TestBench\n" +
                        "  --graph  <graph.fmi>       (Pflicht)\n" +
                        "  --srtm   <srtm_ordner>     (Pflicht)\n" +
                        "  --height <file.height>     (optional)\n" +
                        "  --que    <file.que>        (optional, benoetigt auch --sol)\n" +
                        "  --sol    <file.sol>        (optional, benoetigt auch --que)");
    }
}