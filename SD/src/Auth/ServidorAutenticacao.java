package Auth;

import javax.swing.*;
import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.PrintWriter;
import java.net.ServerSocket;
import java.net.Socket;
import java.util.HashMap;
import java.util.Map;


public class ServidorAutenticacao {
    private static final int PORTA = 9001;
    private static final String IP_LOCALIZACAO = "localhost";
    private static final int PORTA_LOCALIZACAO = 9000;

    //Tabela de usuários; USER -> SENHA
    private static final Map<String, String> usuariosValidos= new HashMap<>();

    static {
        usuariosValidos.put("admin", "admin123");
        usuariosValidos.put("luiz", "luiz");

        usuariosValidos.put("sensor", "sensorPass");
    }

    public static void main(String[] args) {
        System.out.println("=== Servidor de autenticação inicializado ===");
        registrarServico("AUTH", "localhost:" + PORTA);

        try(ServerSocket serverSocket = new ServerSocket(PORTA)){
            while(true){
                Socket socket = serverSocket.accept();
                new Thread(() -> processarAuth(socket)).start();
            }
        } catch(IOException e) {
            e.printStackTrace();
        }
    }

    private static void processarAuth(Socket socket){
        try(BufferedReader in = new BufferedReader( new InputStreamReader(socket.getInputStream()));
            PrintWriter out = new PrintWriter(socket.getOutputStream(), true)){
            //CHECK;USER;PASS
            String mensagem = in.readLine();
            if(mensagem != null && mensagem.startsWith("CHECK;")){
                String[] partes = mensagem.split(";");
                if(partes.length == 3){
                    String login = partes[1];
                    String senha = partes[2];

                    boolean autorizado = false;

                    // Lógica especial para sensores
                    if(login.startsWith("Sensor-") && senha.equals(usuariosValidos.get("sensor"))){
                        autorizado = true;
                    }
                    // Lógica para usuários humanos
                    else if(usuariosValidos.containsKey(login) && usuariosValidos.get(login).equals(senha)){
                        autorizado = true;
                    }
                    if(autorizado){
                        out.println("AUTHORIZED");
                        System.out.println("[AUTH] Acesso PERMITIDO para: " + login);
                    } else {
                        out.println("DENIED");
                        System.out.println("[AUTH] Acesso NEGADO para: " + login);
                    }
                }
            }
        } catch(IOException e) {
            e.printStackTrace();
        }
    }
    private static void registrarServico(String nome, String endereco) {
        try (Socket socket = new Socket(IP_LOCALIZACAO, PORTA_LOCALIZACAO);
             PrintWriter out = new PrintWriter(socket.getOutputStream(), true);
             BufferedReader in = new BufferedReader(new InputStreamReader(socket.getInputStream()))) {
            out.println("REGISTER;" + nome + ";" + endereco);
        } catch (IOException e) {
            System.err.println("Erro ao registrar Auth: " + e.getMessage());
        }
    }
}