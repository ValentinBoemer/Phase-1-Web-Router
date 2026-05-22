import java.util.Arrays;
import java.util.PriorityQueue;

/**
 * Dijkstra-Algorithmus fuer Phase I Aufgabe 3.
 *
 * Kantenkosten: weight * dist_cm + (1 - weight) * heightDiff_cm
 *
 * Lazy-deletion statt decrease-key:
 *   Veraltete PQ-Eintraege werden beim Herausnehmen erkannt
 *   (dist[v] < gespeicherte Distanz) und uebersprungen.
 */
public class Dijkstra1 {

    /** Eintrag in der Priority Queue. */
    private static final class Entry implements Comparable<Entry> {
        final double dist;
        final int    node;

        Entry(double dist, int node) {
            this.dist = dist;
            this.node = node;
        }

        @Override
        public int compareTo(Entry o) {
            return Double.compare(this.dist, o.dist);
        }
    }

    private final Graph   graph;
    private final double[] dist;     // kuerzeste bekannte Distanz vom Startknoten
    private final int[]    prev;     // Vorgaengerkante (-1 = keine)
    private final boolean[] settled; // Knoten endgueltig abgearbeitet?

    public Dijkstra1(Graph graph) {
        int n        = graph.getNodeCount();
        this.graph   = graph;
        this.dist    = new double[n];
        this.prev    = new int[n];
        this.settled = new boolean[n];
    }

    // -------------------------------------------------------------------------
    // Oeffentliche API
    // -------------------------------------------------------------------------

    /**
     * One-to-one Dijkstra von src nach trg.
     * @return kombinierte Pfadkosten, oder -1 wenn nicht erreichbar
     */
    public double oneToOne(int src, int trg, double weight) {
        init(src);
        run(src, trg, weight);
        return dist[trg] == Double.MAX_VALUE ? -1.0 : dist[trg];
    }

    /**
     * One-to-all Dijkstra von src zu allen erreichbaren Knoten.
     * Ergebnis danach per getDist(v) abrufbar.
     */
    public void oneToAll(int src, double weight) {
        init(src);
        run(src, -1, weight);
    }

    /**
     * Vorberechnete Distanz zu nodeIdx (nur nach oneToAll sinnvoll).
     * @return Pfadkosten oder -1 wenn nicht erreichbar
     */
    public double getDist(int nodeIdx) {
        return dist[nodeIdx] == Double.MAX_VALUE ? -1.0 : dist[nodeIdx];
    }

    /**
     * Naiv-O(n) Suche nach dem naechsten Knoten zu (lat, lon).
     * Gemaess Aufgabe 3: muss fuer Deutschland in max. 1 Sekunde fertig sein.
     */
    public int findClosestNode(double lat, double lon) {
        int    bestIdx  = 0;
        double bestDist = Double.MAX_VALUE;
        int n = graph.getNodeCount();
        for (int v = 0; v < n; v++) {
            double dLat = graph.getLat(v) - lat;
            double dLon = graph.getLon(v) - lon;
            double d    = dLat * dLat + dLon * dLon;
            if (d < bestDist) {
                bestDist = d;
                bestIdx  = v;
            }
        }
        return bestIdx;
    }

    // -------------------------------------------------------------------------
    // Intern
    // -------------------------------------------------------------------------

    private void init(int src) {
        Arrays.fill(dist,    Double.MAX_VALUE);
        Arrays.fill(prev,    -1);
        Arrays.fill(settled, false);
        dist[src] = 0.0;
    }

    private void run(int src, int trg, double weight) {
        PriorityQueue<Entry> pq = new PriorityQueue<>();
        pq.offer(new Entry(0.0, src));

        while (!pq.isEmpty()) {
            Entry e = pq.poll();

            // Veralteter Eintrag (lazy deletion)
            if (e.dist > dist[e.node]) continue;

            settled[e.node] = true;

            // Ziel erreicht -> Abbruch bei one-to-one
            if (e.node == trg) break;

            // Alle ausgehenden Kanten relaxieren
            int edgeEnd = graph.getEdgeEnd(e.node);
            for (int ei = graph.getEdgeStart(e.node); ei < edgeEnd; ei++) {
                int v = graph.getEdgeTrg(ei);
                if (settled[v]) continue;

                double newDist = e.dist + graph.getEdgeCost(ei, weight);
                if (newDist < dist[v]) {
                    dist[v] = newDist;
                    prev[v] = ei;
                    pq.offer(new Entry(newDist, v));
                }
            }
        }
    }
}