import java.io.*;
import java.util.HashMap;
import java.util.Map;

public class SrtmLoaderWithReference {
    
    private final Map<Integer, Integer> referenceHeights = new HashMap<>();
    
    /**
     * Lädt Referenzhöhen aus .height Datei
     */
    public SrtmLoaderWithReference(String heightFilePath) throws IOException {
        loadReferenceHeights(heightFilePath);
        System.out.printf("  Geladen: %,d Referenz-Höhen%n", referenceHeights.size());
    }
    
    private void loadReferenceHeights(String path) throws IOException {
        try (BufferedReader br = new BufferedReader(new FileReader(path))) {
            String line;
            while ((line = br.readLine()) != null) {
                line = line.trim();
                if (line.isEmpty()) continue;
                String[] parts = line.split("\\s+");
                int nodeId = Integer.parseInt(parts[0]);
                int heightCm = Integer.parseInt(parts[1]);
                referenceHeights.put(nodeId, heightCm);
            }
        }
    }
    
    /**
     * Weist Höhen zu - verwendet Referenzwerte falls vorhanden
     */
    public int[] assignHeights(Graph graph) {
        int n = graph.getNodeCount();
        int m = graph.getEdgeCount();
        
        int[] nodeHeightCm = new int[n];
        int usedReference = 0;
        int usedInterpolated = 0;
        
        for (int v = 0; v < n; v++) {
            if (referenceHeights.containsKey(v)) {
                nodeHeightCm[v] = referenceHeights.get(v);
                usedReference++;
            } else {
                // Fallback auf originale Interpolation
                // Dafür brauchst du Zugriff auf die originale SrtmLoader-Methode
                nodeHeightCm[v] = interpolateHeight(graph.getLat(v), graph.getLon(v));
                usedInterpolated++;
            }
        }
        
        System.out.printf("  Höhen zugewiesen: %,d Referenz, %,d interpoliert%n", 
            usedReference, usedInterpolated);
        
        // Kantenhöhen berechnen
        for (int e = 0; e < m; e++) {
            int src = getEdgeSrc(graph, e);
            int trg = graph.getEdgeTrg(e);
            int diff = Math.abs(nodeHeightCm[trg] - nodeHeightCm[src]);
            graph.setEdgeHeight(e, diff);
        }
        
        return nodeHeightCm;
    }
    
    /**
     * Hier musst du deine originale Interpolationslogik einfügen
     * (aus SrtmLoader.getElevationCm)
     */
    private int interpolateHeight(double lat, double lon) {
        // Kopiere deine getElevationCm() Logik hier rein
        // Oder mach die Methode in SrtmLoader public/package-private
        return 0; // Placeholder
    }
    
    private int[] edgeSrcCache = null;
    
    private int getEdgeSrc(Graph graph, int edgeIdx) {
        if (edgeSrcCache == null) {
            edgeSrcCache = buildEdgeSrcArray(graph);
        }
        return edgeSrcCache[edgeIdx];
    }
    
    private static int[] buildEdgeSrcArray(Graph graph) {
        int n = graph.getNodeCount();
        int m = graph.getEdgeCount();
        int[] src = new int[m];
        for (int v = 0; v < n; v++) {
            for (int e = graph.getEdgeStart(v); e < graph.getEdgeEnd(v); e++) {
                src[e] = v;
            }
        }
        return src;
    }
}