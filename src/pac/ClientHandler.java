package pac;

import java.io.*;
import java.net.*;

/**
 * Fil que gestiona la conversa amb un client concret.
 */
public class ClientHandler implements Runnable {

    private final Socket socket;
    private final int id;
    private String paraulaClauClient;
    private BufferedReader entrada;
    private PrintWriter salida;
    private volatile boolean actiu = true;
    // Indica si aquest client ha enviat un missatge i espera resposta
    private volatile boolean esperant = false;

    public ClientHandler(Socket socket, int id) {
        this.socket = socket;
        this.id = id;
    }

    @Override
    public void run() {
        try {
            // Llegir la paraula clau del client (primer missatge especial)
            entrada = new BufferedReader(new InputStreamReader(socket.getInputStream()));
            salida = new PrintWriter(socket.getOutputStream(), true);

            // Rebre la paraula clau del client com a primer paquet
            paraulaClauClient = entrada.readLine();

            System.out.println("> Inicializing chat... OK");

            while (actiu) {
                String missatge = entrada.readLine();
                if (missatge == null) {
                    // Client ha tancat connexió
                    break;
                }

                System.out.println("#Rebut del client " + id + ": " + missatge);

                // Comprovar si el client ha enviat la seva pròpia paraula clau
                if (missatge.equals(paraulaClauClient)) {
                    System.out.println("> Client " + id + " keyword detected!");
                    tancar();
                    return;
                }

                // Comprovar si el client ha enviat la paraula clau del servidor
                // -> no es tanca res (per l'enunciat: "Un client utilitza la paraula clau d'un altre client o del servidor: no es tanca cap chat")
                // Simplement s'afegeix a la cua i el servidor respon normalment

                // Afegir a la cua FIFO perquè el servidor pugui respondre
                esperant = true;
                Servidor.afegirACoada(this);

                // Esperar fins que el servidor enviï resposta (esperant = false)
                synchronized (this) {
                    while (esperant && actiu) {
                        try {
                            wait(100);
                        } catch (InterruptedException e) {
                            Thread.currentThread().interrupt();
                            break;
                        }
                    }
                }
            }

        } catch (IOException e) {
            if (actiu) {
                System.err.println("[ERROR] Client " + id + ": " + e.getMessage());
            }
        } finally {
            System.out.println("> Closing chat... OK");
            Servidor.eliminarClient(this);
            try { if (socket != null) socket.close(); } catch (IOException e) { /* ignorar */ }
        }
    }

    public void enviarMissatge(String missatge) {
        if (salida != null) {
            salida.println(missatge);
        }
        esperant = false;
        synchronized (this) {
            notifyAll();
        }
    }

    public void enviarMissatgeITancar(String missatge) {
        if (salida != null) {
            salida.println(missatge);
        }
        esperant = false;
        actiu = false;
        synchronized (this) {
            notifyAll();
        }
    }

    public void tancar() {
        actiu = false;
        esperant = false;
        synchronized (this) {
            notifyAll();
        }
        try {
            if (socket != null && !socket.isClosed()) socket.close();
        } catch (IOException e) {
            // ignorar
        }
    }

    public boolean esperantResposta() {
        return esperant;
    }

    public int getId() {
        return id;
    }

    public String getParaulaClauClient() {
        return paraulaClauClient;
    }
}
