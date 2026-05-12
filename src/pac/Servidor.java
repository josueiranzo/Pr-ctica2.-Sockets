package pac;

import java.io.*;
import java.net.*;
import java.util.*;

/**
 * Servidor de Chat amb Sockets - Multi-client amb fils
 * Ús: java pac.Servidor <port> <paraulaClau> <maxClients>
 * Exemple: java pac.Servidor 1234 Cleopatra 5
 */
public class Servidor {

    private static final List<ClientHandler> clients = Collections.synchronizedList(new ArrayList<>());
    private static String paraulaClauServidor;
    private static volatile boolean servidorActiu = true;
    private static volatile boolean primeraConnexio = false;
    private static ServerSocket serverSocket;
    private static final LinkedList<ClientHandler> coadEspera = new LinkedList<>();

    public static void main(String[] args) {
        if (args.length < 3) {
            System.out.println("Ús: java pac.Servidor <port> <paraulaClau> <maxClients>");
            System.out.println("Exemple: java pac.Servidor 1234 Cleopatra 5");
            return;
        }

        int port = Integer.parseInt(args[0]);
        paraulaClauServidor = args[1];
        int maxClients = Integer.parseInt(args[2]);

        System.out.println("PORT_SERVIDOR: " + port);
        System.out.println("PARAULA_CLAU_SERVIDOR: \"" + paraulaClauServidor + "\"");
        System.out.println();

        try {
            System.out.println("> Server chat at port " + port);
            serverSocket = new ServerSocket(port);
            System.out.println("> Inicializing server... OK");

            Thread inputThread = new Thread(Servidor::llegirTeclat);
            inputThread.setDaemon(true);
            inputThread.start();

            int clientCount = 0;

            while (servidorActiu) {
                serverSocket.setSoTimeout(500);
                Socket socket;
                try {
                    socket = serverSocket.accept();
                } catch (SocketTimeoutException e) {
                    if (primeraConnexio && clients.isEmpty() && servidorActiu) {
                        servidorActiu = false;
                    }
                    continue;
                }

                if (!servidorActiu) { socket.close(); break; }

                synchronized (clients) {
                    if (clients.size() >= maxClients) { socket.close(); continue; }
                }

                clientCount++;
                int clientId = clientCount;
                System.out.println("> Connection from client " + clientId + " ... OK");
                primeraConnexio = true;

                ClientHandler handler = new ClientHandler(socket, clientId);
                clients.add(handler);
                new Thread(handler).start();
            }

        } catch (IOException e) {
            if (servidorActiu) System.err.println("[ERROR] Servidor: " + e.getMessage());
        } finally {
            System.out.println("> Closing server... OK");
            System.out.println("> Bye!");
        }
    }

    private static void llegirTeclat() {
        Scanner teclado = new Scanner(System.in);
        while (servidorActiu) {
            if (!teclado.hasNextLine()) break;
            String missatge = teclado.nextLine();

            ClientHandler target;
            synchronized (coadEspera) {
                target = coadEspera.poll();
            }

            if (target == null) continue;

            System.out.println("#Enviar al client " + target.getId() + ": " + missatge);

            if (missatge.equals(target.getParaulaClauClient())) {
                System.out.println("> Client " + target.getId() + " keyword detected!");
                target.enviarMissatgeITancar(missatge);
            } else if (missatge.equals(paraulaClauServidor)) {
                target.enviarMissatge(missatge);
                tancarTots();
            } else {
                target.enviarMissatge(missatge);
            }
        }
    }

    public static void afegirACoada(ClientHandler client) {
        synchronized (coadEspera) { coadEspera.add(client); }
    }

    public static void tancarTots() {
        servidorActiu = false;
        List<ClientHandler> copia;
        synchronized (clients) { copia = new ArrayList<>(clients); }
        for (ClientHandler c : copia) c.tancar();
        try {
            if (serverSocket != null && !serverSocket.isClosed()) serverSocket.close();
        } catch (IOException e) { /* ignorar */ }
    }

    public static void eliminarClient(ClientHandler client) {
        synchronized (coadEspera) { coadEspera.remove(client); }
        clients.remove(client);
        if (primeraConnexio && clients.isEmpty() && servidorActiu) {
            servidorActiu = false;
            try {
                if (serverSocket != null && !serverSocket.isClosed()) serverSocket.close();
            } catch (IOException e) { /* ignorar */ }
        }
    }

    // -------------------------------------------------------------------------
    // Clase interna: gestiona la conversa amb un client en un fil propi
    // -------------------------------------------------------------------------
    static class ClientHandler implements Runnable {

        private final Socket socket;
        private final int id;
        private String paraulaClauClient;
        private BufferedReader entrada;
        private PrintWriter salida;
        private volatile boolean actiu = true;
        private volatile boolean esperant = false;

        ClientHandler(Socket socket, int id) {
            this.socket = socket;
            this.id = id;
        }

        @Override
        public void run() {
            try {
                entrada = new BufferedReader(new InputStreamReader(socket.getInputStream()));
                salida  = new PrintWriter(socket.getOutputStream(), true);

                // Primer paquet: paraula clau del client
                paraulaClauClient = entrada.readLine();
                System.out.println("> Inicializing chat... OK");

                while (actiu) {
                    String missatge = entrada.readLine();
                    if (missatge == null) break;

                    System.out.println("#Rebut del client " + id + ": " + missatge);

                    if (missatge.equals(paraulaClauClient)) {
                        System.out.println("> Client " + id + " keyword detected!");
                        tancar();
                        return;
                    }

                    // Afegir a la cua FIFO i esperar resposta del servidor
                    esperant = true;
                    Servidor.afegirACoada(this);

                    synchronized (this) {
                        while (esperant && actiu) {
                            try { wait(100); } catch (InterruptedException e) {
                                Thread.currentThread().interrupt(); break;
                            }
                        }
                    }
                }

            } catch (IOException e) {
                if (actiu) System.err.println("[ERROR] Client " + id + ": " + e.getMessage());
            } finally {
                System.out.println("> Closing chat... OK");
                Servidor.eliminarClient(this);
                try { if (socket != null) socket.close(); } catch (IOException e) { /* ignorar */ }
            }
        }

        void enviarMissatge(String missatge) {
            if (salida != null) salida.println(missatge);
            esperant = false;
            synchronized (this) { notifyAll(); }
        }

        void enviarMissatgeITancar(String missatge) {
            if (salida != null) salida.println(missatge);
            esperant = false;
            actiu = false;
            synchronized (this) { notifyAll(); }
        }

        void tancar() {
            actiu = false;
            esperant = false;
            synchronized (this) { notifyAll(); }
            try { if (socket != null && !socket.isClosed()) socket.close(); } catch (IOException e) { /* ignorar */ }
        }

        int getId() { return id; }
        String getParaulaClauClient() { return paraulaClauClient; }
    }
}
