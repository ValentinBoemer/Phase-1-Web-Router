import java.io.BufferedReader;
import java.io.FileReader;
import java.io.BufferedWriter;
import java.io.FileWriter;
import java.io.IOException;
import java.util.Scanner;

public class Benchmark {
    private static void printHelp() {
        System.out.println("Usage: ");
        System.out.println(    "--graph <path_to_graph_file> \n"
                +     "--srtm <path_to_srtm_folder> \n"
                +     "--que <path_to_queue_file> \n"
                +     "--sol <path_to_solution_file> \n"
                +     "--oneToAll <lat> <lon> <weight>\n"
                +     "--server <path_to_html>\n"
                +     "--useALT");
    }

    public static void main(String[] args) throws IOException {
        String graphPath = null, srtmPath = null, queuePath = null,
                solPath = null, pathToHTML = null;
        double oneToAll_lat = 0, oneToAll_lon = 0, oneToAll_weight = 0.1;
        boolean runOneToAll = false, startServer = false, useALT = false;

        // parse args
        for (int i = 0; i < args.length; i++) {
            if (args[i].equals("--graph")) {
                graphPath = args[++i];
            } else if (args[i].equals("--srtm")) {
                srtmPath = args[++i];
            } else if (args[i].equals("--que")) {
                queuePath = args[++i];
            } else if (args[i].equals("--sol")) {
                solPath = args[++i];
            } else if (args[i].equals("--server")) {
                pathToHTML = args[++i];
                startServer = true;
            } else if (args[i].equals("--oneToAll")) {
                runOneToAll = true;
                oneToAll_lat    = Double.parseDouble(args[++i]);
                oneToAll_lon    = Double.parseDouble(args[++i]);
                oneToAll_weight = Double.parseDouble(args[++i]);
            } else if (args[i].equals("--useALT")) {
                useALT = true;
            } else {
                printHelp();
                System.exit(0);
            }
        }

        // read graph
        System.out.println("Reading graph file: " + graphPath
                + ", with srtm folder: " + srtmPath);
        long graphRead_startTime = System.currentTimeMillis();

        // Phase I Aufgabe 1: Graph einlesen
        Graph graph = Graph.readFromFile(graphPath);

        // Phase I Aufgabe 2: Hoehendata via SRTM setzen
        if (srtmPath != null) {
            SrtmLoader srtmLoader = new SrtmLoader(srtmPath);
            srtmLoader.assignHeights(graph);
        }

        Dijkstra dijkstra = null;

        if (!useALT) {
            // Phase I Aufgabe 3: Dijkstra initialisieren
            dijkstra = new Dijkstra(graph);
        } else {
            // Phase III: ALT initialisieren
            // TODO: init ALT
        }

        System.out.println("\tgraph read took "
                + (System.currentTimeMillis() - graphRead_startTime) + "ms");

        // run multiple one-to-one
        if (queuePath == null || solPath == null) {
            System.out.println("Skipping multiple one-to-one Dijkstras, "
                    + "because there is no .que or no .sol file");
        } else {
            System.out.println("Running one-to-one Dijkstras for queries in "
                    + ".que file " + queuePath);
            long multipleQueues_startTime = System.currentTimeMillis();
            try {
                BufferedReader reader = new BufferedReader(new FileReader(queuePath));
                BufferedWriter writer = new BufferedWriter(new FileWriter(solPath));
                String currLine;
                while ((currLine = reader.readLine()) != null) {
                    String[] values = currLine.split(" ");
                    int    sourceId = Integer.parseInt(values[0]);
                    int    targetId = Integer.parseInt(values[1]);
                    double weight   = Double.parseDouble(values[2]);

                    double oneToOneDistance;
                    if (!useALT) {
                        // Phase I Aufgabe 3: one-to-one Dijkstra
                        oneToOneDistance = dijkstra.oneToOne(sourceId, targetId, weight);
                        if (sourceId == 334353 && targetId == 300702) {  // Query 1 aus deinem Test
                            System.out.printf("Debug Query: src=%d, trg=%d, weight=%.4f%n",
                                    sourceId, targetId, weight);
                        }
                    } else {
                        // Phase III: one-to-one mit Landmarks
                        // TODO: run one-to-one dijkstra with landmarks
                        oneToOneDistance = -1;
                    }
                    writer.write(oneToOneDistance + "\n");
                }
                reader.close();
                writer.close();
            } catch (Exception e) {
                System.out.println("Exception...");
                e.printStackTrace();
            }
            System.out.println("\tprocessing .que file took "
                    + (System.currentTimeMillis() - multipleQueues_startTime) + "ms");
        }

        // run one-to-all
        if (!runOneToAll) {
            System.out.println("Skipping one-to-all Dijkstras, "
                    + "because there was no point provided");
        } else {
            System.out.println("Finding closest node to coordinates "
                    + oneToAll_lat + " " + oneToAll_lon);
            long findClosestNode_startTime = System.currentTimeMillis();

            // Phase I Aufgabe 3: naechsten Knoten finden
            int closestNodeId = dijkstra.findClosestNode(oneToAll_lat, oneToAll_lon);
            System.out.println("\tfinding closest node took "
                    + (System.currentTimeMillis() - findClosestNode_startTime) + "ms"
                    + "  (nodeId=" + closestNodeId + ")");

            System.out.println("Computing one-to-all Dijkstra from node id " + closestNodeId);
            long oneToAllStart = System.currentTimeMillis();
            if (!useALT) {
                // Phase I Aufgabe 3: one-to-all Dijkstra
                dijkstra.oneToAll(closestNodeId, oneToAll_weight);
            } else {
                // Phase III: one-to-all mit Landmarks
                // TODO: run one-to-all dijkstra with landmarks
            }
            System.out.println("\tone-to-all Dijkstra took "
                    + (System.currentTimeMillis() - oneToAllStart) + "ms");

            // Zielknoten vom Nutzer abfragen
            System.out.print("Enter target node id... ");
            Scanner scanner = new Scanner(System.in);
            int targetNodeId = scanner.nextInt();
            scanner.close();

            // Phase I Aufgabe 3: vorberechnete Distanz ausgeben
            double oneToAllDistance = dijkstra.getDist(targetNodeId);
            System.out.println("Distance from " + closestNodeId
                    + " to " + targetNodeId + " is " + oneToAllDistance);
        }

        if (!startServer) {
            System.out.println("Skipping server mode");
        } else {
            // Phase II: Server starten
            // TODO: start server
        }
    }
}
