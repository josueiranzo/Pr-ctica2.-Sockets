package pac;

import java.io.*;
import java.net.*;
import java.util.Scanner;

/**
 * Client de Chat amb Sockets
 * Ús: java pac.Cliente <host> <port> <paraulaClau>
 * Exemple: java pac.Cliente localhost 1234 MarcAntoni
 */
public class Cliente {

    public static void main(String[] args) {
        if (args.length < 3) {
            System.out.println("Ús: java pac.Cliente <host> <port> <paraulaClau>");
            System.out.println("Exemple: java pac.Cliente localhost 1234 MarcAntoni");
            return;
        }

        String host = args[0];
        int port = Integer.parseInt(args[1]);
        String paraulaClauClient = args[2];

        System.out.println("PORT_SERVIDOR: " + port);
        System.out.println("PARAULA_CLAU_CLIENT: \"" + paraulaClauClient + "\"");
        System.out.println();

        Socket socket = null;
        BufferedReader entrada = null;
        PrintWriter salida = null;
        Scanner teclado = null;

        try {
            System.out.println("> Client chat to port " + port);

            socket = new Socket(host, port);

            System.out.println("> Inicializing client... OK");

            entrada = new BufferedReader(new InputStreamReader(socket.getInputStream()));
            salida = new PrintWriter(socket.getOutputStream(), true);
            teclado = new Scanner(System.in);

            // Enviar la paraula clau al servidor com a primer paquet d'identificació
            salida.println(paraulaClauClient);

            System.out.println("> Inicializing chat... OK");

            boolean continuar = true;
            while (continuar) {
                // Llegir missatge de l'usuari
                String missatgeEnviar = teclado.nextLine();

                System.out.println("#Enviar al servidor: " + missatgeEnviar);
                salida.println(missatgeEnviar);

                // Comprovar si el client ha usat la seva paraula clau
                if (missatgeEnviar.equals(paraulaClauClient)) {
                    System.out.println("> Client keyword detected!");
                    continuar = false;
                    break;
                }

                // Esperar resposta del servidor
                String resposta = entrada.readLine();

                if (resposta == null) {
                    System.out.println("> Closing chat... OK");
                    break;
                }

                System.out.println("#Rebut del servidor: " + resposta);

                // Comprovar si el servidor ha enviat la paraula clau del client
                if (resposta.equals(paraulaClauClient)) {
                    System.out.println("> Client keyword detected!");
                    continuar = false;
                }
            }

        } catch (ConnectException e) {
            System.err.println("[ERROR] No es pot connectar al servidor: " + e.getMessage());
        } catch (IOException e) {
            System.err.println("[ERROR] Excepció de xarxa: " + e.getMessage());
        } finally {
            try {
                if (teclado != null) teclado.close();
                if (entrada != null) entrada.close();
                if (salida != null) salida.close();
                if (socket != null) socket.close();
            } catch (IOException e) {
                System.err.println("[ERROR] En tancar: " + e.getMessage());
            }
            System.out.println("> Closing client... OK");
            System.out.println("> Bye!");
        }
    }
}
