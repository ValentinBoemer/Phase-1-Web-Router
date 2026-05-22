import java.util.Arrays;
import java.util.PriorityQueue;

/**
 * Dijkstra's algorithm implementation for one-to-one and one-to-all shortest paths.
 * 
 * The graph uses edge costs combining distance and height difference:
 *   cost = weight * distCm + (1 - weight) * heightCm
 */
public class Dijkstra {
    
    private final Graph graph;
    private double[] dist;           // distance array for one-to-all results
    private boolean[] settled;       // whether node is settled (for early termination)
    private int sourceNode;          // source node of last computation
    
    /**
     * Constructor - stores reference to graph but does not precompute anything.
     * 
     * @param graph the graph on which Dijkstra will run
     */
    public Dijkstra(Graph graph) {
        this.graph = graph;
        this.dist = null;
        this.settled = null;
        this.sourceNode = -1;
    }
    
    // ========================================================================
    // One-to-One Dijkstra
    // ========================================================================
    
    /**
     * Computes shortest path distance from source to target.
     * Early terminates when target is settled.
     * 
     * @param sourceId source node index
     * @param targetId target node index
     * @param weight   weight between 0 and 1 (0 = only height, 1 = only distance)
     * @return shortest distance (cost) from source to target, or -1 if unreachable
     */
//    public double oneToOne(int sourceId, int targetId, double weight) {
//        // Validate input
//        int n = graph.getNodeCount();
//        if (sourceId < 0 || sourceId >= n || targetId < 0 || targetId >= n) {
//            return -1;
//        }
//
//        // Early return if source == target
//        if (sourceId == targetId) {
//            return 0.0;
//        }
//
//        // Initialize data structures
//        double[] localDist = new double[n];
//        Arrays.fill(localDist, Double.POSITIVE_INFINITY);
//        localDist[sourceId] = 0.0;
//
//        // Priority queue: (distance, nodeId)
//        PriorityQueue<NodeDist> pq = new PriorityQueue<>();
//        pq.offer(new NodeDist(sourceId, 0.0));
//
//        // Optional: settled array for early termination
//        boolean[] localSettled = new boolean[n];
//
//        while (!pq.isEmpty()) {
//            NodeDist current = pq.poll();
//            int u = current.node;
//            if (u == targetId) {
//                return dist[targetId]; // Sofort abbrechen, wenn das Ziel "settled" ist!
//            }
//
//            double distU = current.dist;
//
//
//            // Skip stale entries
//            if (distU > localDist[u]) {
//                continue;
//            }
//
//            // Early termination: target is settled
//            if (u == targetId) {
//                return distU;
//            }
//
//            // Mark as settled
//            localSettled[u] = true;
//
//            // Relax all outgoing edges
//            for (int e = graph.getEdgeStart(u); e < graph.getEdgeEnd(u); e++) {
//                int v = graph.getEdgeTrg(e);
//
//                // Skip if already settled
//                if (localSettled[v]) {
//                    continue;
//                }
//
//                double edgeCost = graph.getEdgeCost(e, weight);
//                double newDist = distU + edgeCost;
//
//                if (newDist < localDist[v] - 1e-9) {  // tolerance for floating point
//                    localDist[v] = newDist;
//                    pq.offer(new NodeDist(v, newDist));
//                }
//            }
//        }
//
//        // Target not reachable
//        return -1.0;
//    }
    
    // ========================================================================
    // One-to-All Dijkstra
    // ========================================================================
    public double oneToOne(int sourceId, int targetId, double weight) {
        int n = graph.getNodeCount();

        // 1. Array-Initialisierung (Behebt die NullPointerException)
        if (this.dist == null || this.dist.length != n) {
            this.dist = new double[n];
        }
        if (this.settled == null || this.settled.length != n) {
            this.settled = new boolean[n];
        }

        // 2. Arrays für den aktuellen Durchlauf zurücksetzen
        Arrays.fill(this.dist, Double.POSITIVE_INFINITY);
        Arrays.fill(this.settled, false);

        // 3. Startknoten vorbereiten
        this.dist[sourceId] = 0.0;
        this.sourceNode = sourceId;

        PriorityQueue<NodeDist> pq = new PriorityQueue<>();
        pq.add(new NodeDist(sourceId, 0.0));

        // 4. Die Hauptschleife mit deinem frühen Abbruch (Target-Termination)
        while (!pq.isEmpty()) {
            NodeDist curr = pq.poll();
            int u = curr.node;

            // Wenn dieser Knoten bereits abgearbeitet wurde, überspringen
            if (this.settled[u]) continue;
            this.settled[u] = true;

            // DEIN EINGEFÜGTER ABBRUCH:
            if (u == targetId) {
                return this.dist[targetId]; // Sofort abbrechen, wenn das Ziel "settled" ist!
            }

            // Kanten relaxieren (Entspannungsschritt)
            for (int e = graph.getEdgeStart(u); e < graph.getEdgeEnd(u); e++) {
                int v = graph.getEdgeTrg(e);
                if (this.settled[v]) continue;

                double cost = graph.getEdgeCost(e, weight);
                double newDist = this.dist[u] + cost;

                if (newDist < this.dist[v]) {
                    this.dist[v] = newDist;
                    pq.add(new NodeDist(v, newDist));
                }
            }
        }

        // Falls die Schleife endet und das Ziel nicht erreicht wurde (z.B. unverbunden)
        return this.dist[targetId] == Double.POSITIVE_INFINITY ? -1.0 : this.dist[targetId];
    }
    /**
     * Computes shortest path distances from source to all nodes.
     * Stores distances internally for later retrieval via getDist().
     * 
     * @param sourceId source node index
     * @param weight   weight between 0 and 1
     */
    public void oneToAll(int sourceId, double weight) {
        int n = graph.getNodeCount();
        
        // Validate source
        if (sourceId < 0 || sourceId >= n) {
            this.dist = null;
            this.settled = null;
            this.sourceNode = -1;
            return;
        }
        
        // Initialize distance array
        this.dist = new double[n];
        Arrays.fill(this.dist, Double.POSITIVE_INFINITY);
        this.dist[sourceId] = 0.0;
        this.sourceNode = sourceId;
        
        // Priority queue
        PriorityQueue<NodeDist> pq = new PriorityQueue<>();
        pq.offer(new NodeDist(sourceId, 0.0));
        
        // Settled array optional but helps performance
        this.settled = new boolean[n];
        
        while (!pq.isEmpty()) {
            NodeDist current = pq.poll();
            int u = current.node;
            double distU = current.dist;
            
            // Skip stale entries
            if (distU > this.dist[u]) {
                continue;
            }
            
            // Mark as settled
            this.settled[u] = true;
            
            // Relax all outgoing edges
            for (int e = graph.getEdgeStart(u); e < graph.getEdgeEnd(u); e++) {
                int v = graph.getEdgeTrg(e);
                
                // Skip if already settled
                if (this.settled[v]) {
                    continue;
                }
                
                double edgeCost = graph.getEdgeCost(e, weight);
                double newDist = distU + edgeCost;
                
                if (newDist < this.dist[v] - 1e-9) {
                    this.dist[v] = newDist;
                    pq.offer(new NodeDist(v, newDist));
                }
            }
        }
    }
    
    /**
     * Returns precomputed distance from last oneToAll source to given target.
     * Must be called after oneToAll().
     * 
     * @param targetId target node index
     * @return distance from source to target, or -1 if not computed or unreachable
     */
    public double getDist(int targetId) {
        if (this.dist == null || targetId < 0 || targetId >= this.dist.length) {
            return -1.0;
        }
        double d = this.dist[targetId];
        if (Double.isInfinite(d)) {
            return -1.0;
        }
        return d;
    }
    
    // ========================================================================
    // Helper: Find closest node to coordinates
    // ========================================================================
    
    /**
     * Finds the node with minimum Euclidean distance to given coordinates.
     * Naive O(n) implementation as allowed by specification (< 1 second).
     * 
     * @param lat latitude
     * @param lon longitude
     * @return node ID of closest node
     */
    public int findClosestNode(double lat, double lon) {
        int n = graph.getNodeCount();
        int bestNode = -1;
        double bestDistSq = Double.POSITIVE_INFINITY;
        
        for (int i = 0; i < n; i++) {
            double dlat = graph.getLat(i) - lat;
            double dlon = graph.getLon(i) - lon;
            double distSq = dlat * dlat + dlon * dlon;
            
            if (distSq < bestDistSq) {
                bestDistSq = distSq;
                bestNode = i;
            }
        }
        
        return bestNode;
    }
    
    // ========================================================================
    // Helper class for PriorityQueue
    // ========================================================================
    
    /**
     * Helper class for priority queue entries.
     * Implements Comparable for natural ordering by distance.
     */
    private static class NodeDist implements Comparable<NodeDist> {
        final int node;
        final double dist;
        
        NodeDist(int node, double dist) {
            this.node = node;
            this.dist = dist;
        }
        
        @Override
        public int compareTo(NodeDist other) {
            // Double.compare handles NaN correctly
            return Double.compare(this.dist, other.dist);
        }
    }
}