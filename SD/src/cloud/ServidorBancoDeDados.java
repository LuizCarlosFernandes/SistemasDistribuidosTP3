package cloud;

import leitura.LeituraSensor;
import leitura.MensagemIntegridade;

import java.io.*;
import java.net.ServerSocket;
import java.net.Socket;
import java.util.ArrayList;
import java.util.List;
import java.util.Scanner;

public class ServidorBancoDeDados {
    //Porta padrão que será trocada pelo input do usuário
    private static int PORTA = 9002;
    private static final String IP_LOCALIZACAO = "localhost";
    private static final int PORTA_LOCALIZACAO = 9000;

    private static final List<LeituraSensor> tabelaleituras = new ArrayList<>();

    public static void main(String[] args) {
        Scanner scanner = new Scanner(System.in);
        System.out.println("=== CONFIGURAÇÃO INICIAL DO BANCO DE DADOS ===");
        System.out.print("Digite a porta para esta instância do DB: ");
        try {
            PORTA = scanner.nextInt();
        } catch (Exception e) {
            System.err.println("Entrada inválida. Usando porta padrão " + PORTA);
        }

        System.out.println("=== SERVIDOR DE BANCO DE DADOS INICIALIZADO ===");
        registrarServico("DATABASE", "localhost:" + PORTA);

        Runtime.getRuntime().addShutdownHook(new Thread(() -> {
            System.out.println("\n[Shutdown] Encerrando DB na porta " + PORTA + "...");
            desregistrarServico("DATABASE", "localhost:" + PORTA);
        }));

        try(ServerSocket serverSocket = new ServerSocket(PORTA)){
            while(true){
                Socket socket = serverSocket.accept();
                new Thread(new ManipuladorDB(socket)).start();
            }
        } catch (IOException e) {
            e.printStackTrace();
        }
    }

    private static class ManipuladorDB implements Runnable{
        private Socket socket;
        public ManipuladorDB(Socket socket){
            this.socket = socket;
        }

        @Override
        public void run() {
            try(ObjectInputStream ois = new ObjectInputStream(socket.getInputStream());
                ObjectOutputStream oos = new ObjectOutputStream(socket.getOutputStream())){

                String comando = (String) ois.readObject();


                if("INSERT".equals(comando)){
                    // Recebe envelope de segurança
                    MensagemIntegridade envelope = (MensagemIntegridade) ois.readObject();
                    try {
                        LeituraSensor dado = (LeituraSensor) envelope.getConteudo();
                        synchronized (tabelaleituras) {
                            tabelaleituras.add(dado);
                        }
                        System.out.println("[DB-" + PORTA + "] Insert OK. Total: " + tabelaleituras.size());
                        oos.writeObject("OK");
                    } catch (SecurityException e) {
                        System.err.println("[DB] Checksum falhou!");
                        oos.writeObject("ERROR_INTEGRITY");
                    }
                }else if("SELECT_ALL".equals(comando)){
                    synchronized (tabelaleituras){
                        oos.writeObject(new ArrayList<>(tabelaleituras));
                    }
                    System.out.println("[DB-" + PORTA + "] Select enviado.");
                }
            }catch (Exception e){}
        }
    }
    private static void registrarServico(String nome, String endereco) {
        try (Socket socket = new Socket(IP_LOCALIZACAO, PORTA_LOCALIZACAO);
             PrintWriter out = new PrintWriter(socket.getOutputStream(), true);
             BufferedReader in = new BufferedReader(new InputStreamReader(socket.getInputStream()))) {
            out.println("REGISTER;" + nome + ";" + endereco);
        } catch (IOException e) {
            System.err.println("Erro ao registrar DB: " + e.getMessage());
        }
    }

    private static void desregistrarServico(String nome, String endereco) {
        try (Socket socket = new Socket(IP_LOCALIZACAO, PORTA_LOCALIZACAO);
             PrintWriter out = new PrintWriter(socket.getOutputStream(), true)) {
            // Protocolo: DEREGISTER;NOME;IP:PORTA
            out.println("DEREGISTER;" + nome + ";" + endereco);
        } catch (IOException e) {
            System.err.println("Erro ao desregistrar DB: " + e.getMessage());
        }
    }

}
