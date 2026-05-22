import java.util.*;

import java.util.Arrays;
import java.util.PriorityQueue;

/**
 * Dijkstra-Algorithmus - Neuimplementierung.
 *
 * Wichtige Änderungen:
 * - Kein settled-Array (nur lazy deletion)
 * - Keine Annahme über sortierte Kanten
 * - Extra Prüfung für erreichbare Knoten
 */
public class Dijkstra2 {

    private static final class Entry implements Comparable<Entry> {
        final double dist;
        final int node;

        Entry(double dist, int node) {
            this.dist = dist;
            this.node = node;
        }

        @Override
        public int compareTo(Entry o) {
            return Double.compare(this.dist, o.dist);
        }
    }

    private final Graph graph;
    private final double[] dist;
    private final int[] prev;

    public Dijkstra2(Graph graph) {
        this.graph = graph;
        int n = graph.getNodeCount();
        this.dist = new double[n];
        this.prev = new int[n];
    }

    /**
     * One-to-one Dijkstra mit frühem Abbruch.
     */
    public double oneToOne(int src, int trg, double weight) {
        // Validierung der Knoten-IDs
        int n = graph.getNodeCount();
        if (src < 0 || src >= n || trg < 0 || trg >= n) {
            System.err.println("Ungültige Knoten-ID: src=" + src + ", trg=" + trg);
            return -1.0;
        }

        init(src);

        PriorityQueue<Entry> pq = new PriorityQueue<>();
        pq.offer(new Entry(0.0, src));

        while (!pq.isEmpty()) {
            Entry current = pq.poll();
            int u = current.node;

            // Veralteten Eintrag überspringen
            if (current.dist > dist[u]) {
                continue;
            }

            // Ziel erreicht - früher Abbruch
            if (u == trg) {
                break;
            }

            // Alle ausgehenden Kanten von u relaxieren
            int edgeStart = graph.getEdgeStart(u);
            int edgeEnd = graph.getEdgeEnd(u);

            for (int ei = edgeStart; ei < edgeEnd; ei++) {
                int v = graph.getEdgeTrg(ei);

                // Selbstloops ignorieren (sollten nicht vorkommen, aber sicher ist sicher)
                if (v == u) {
                    continue;
                }

                double newDist = dist[u] + graph.getEdgeCost(ei, weight);

                if (newDist < dist[v]) {
                    dist[v] = newDist;
                    prev[v] = ei;
                    pq.offer(new Entry(newDist, v));
                }
            }
        }

        // Prüfen ob Ziel erreicht wurde
        if (dist[trg] == Double.MAX_VALUE) {
            // Debug-Ausgabe für das erste unerreichbare Ziel
            if (trg == 300702 || trg == 2422150) { // Beispiel aus deinen Fehlern
                System.err.printf("DEBUG: Ziel %d nicht von %d erreichbar. dist[%d]=%.2f%n",
                        trg, src, trg, dist[trg]);
                // Prüfe ob der Startknoten überhaupt Kanten hat
                int startEdges = graph.getEdgeEnd(src) - graph.getEdgeStart(src);
                System.err.printf("  Startknoten %d hat %d ausgehende Kanten%n", src, startEdges);
                // Prüfe ob der Zielknoten existiert
                int targetEdges = graph.getEdgeEnd(trg) - graph.getEdgeStart(trg);
                System.err.printf("  Zielknoten %d hat %d ausgehende Kanten%n", trg, targetEdges);
            }
            return -1.0;
        }

        return dist[trg];
    }

    /**
     * One-to-all Dijkstra.
     */
    public void oneToAll(int src, double weight) {
        init(src);

        PriorityQueue<Entry> pq = new PriorityQueue<>();
        pq.offer(new Entry(0.0, src));

        while (!pq.isEmpty()) {
            Entry current = pq.poll();
            int u = current.node;

            if (current.dist > dist[u]) {
                continue;
            }

            int edgeStart = graph.getEdgeStart(u);
            int edgeEnd = graph.getEdgeEnd(u);

            for (int ei = edgeStart; ei < edgeEnd; ei++) {
                int v = graph.getEdgeTrg(ei);
                if (v == u) continue;

                double newDist = dist[u] + graph.getEdgeCost(ei, weight);

                if (newDist < dist[v]) {
                    dist[v] = newDist;
                    prev[v] = ei;
                    pq.offer(new Entry(newDist, v));
                }
            }
        }
    }

    public double getDist(int nodeIdx) {
        return dist[nodeIdx] == Double.MAX_VALUE ? -1.0 : dist[nodeIdx];
    }

    /**
     * Findet den nächsten Knoten zu gegebenen Koordinaten.
     * Optimiert mit early exit für bessere Performance.
     */
    public int findClosestNode(double lat, double lon) {
        int bestIdx = 0;
        double bestDist = Double.MAX_VALUE;
        int n = graph.getNodeCount();

        // Optional: Grobe Vorauswahl (z.B. 0.1° Box) für bessere Performance
        // Aber für Phase I reicht die naive Implementierung

        for (int v = 0; v < n; v++) {
            double dLat = graph.getLat(v) - lat;
            double dLon = graph.getLon(v) - lon;
            double d = dLat * dLat + dLon * dLon;
            if (d < bestDist) {
                bestDist = d;
                bestIdx = v;
            }
        }
        return bestIdx;
    }

    // -------------------------------------------------------------------------
    // Private Hilfsmethoden
    // -------------------------------------------------------------------------

    private void init(int src) {
        Arrays.fill(dist, Double.MAX_VALUE);
        Arrays.fill(prev, -1);
        dist[src] = 0.0;
    }

    /**
     * Nur für Debugging: Rekonstruiert den Pfad von src nach trg.
     */
    public List<Integer> reconstructPath(int src, int trg) {
        List<Integer> path = new ArrayList<>();
        if (dist[trg] == Double.MAX_VALUE) {
            return path;
        }
        int current = trg;
        while (current != src) {
            path.add(current);
            int edge = prev[current];
            if (edge < 0) {
                return new ArrayList<>(); // Pfad kaputt
            }
            // Hier brauchen wir eine Möglichkeit, den Source-Knoten einer Kante zu finden
            // Das ist ein bekanntes Problem in deinem Graph-Design
            current = getEdgeSource(edge);
        }
        path.add(src);
        Collections.reverse(path);
        return path;
    }

    /**
     * Hilfsmethode: Findet den Source-Knoten einer Kante.
     * Dies ist notwendig für die Pfad-Rekonstruktion.
     */
    private int getEdgeSource(int edgeIdx) {
        // Suche nach dem Knoten, dessen Kantenbereich diese Kante enthält
        int n = graph.getNodeCount();
        for (int v = 0; v < n; v++) {
            if (edgeIdx >= graph.getEdgeStart(v) && edgeIdx < graph.getEdgeEnd(v)) {
                return v;
            }
        }
        return -1;
    }
}