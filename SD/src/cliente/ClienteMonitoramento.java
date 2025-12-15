package cliente;

import leitura.MensagemIntegridade;

import java.io.*;
import java.net.HttpURLConnection;
import java.net.Socket;
import java.net.URL;
import java.util.Scanner;

public class ClienteMonitoramento {
        //Funcionamento com HTTP
    private static final String IP_LOCALIZACAO = "localhost";
    private static final int PORTA_LOCALIZACAO = 9000;

    private static final int PORTA_AUTH = 9001;


    public static void main(String[] args) {
        Scanner scanner = new Scanner(System.in);
        System.out.println("=== CLIENTE DE GESTÃO AMBIENTAL ===");

        // DESCOBERTA: Busca o serviço HTTP
        System.out.println("[Sistema] Buscando Cloud-HTTP no servidor de localização...");
        String enderecoCloud = descobrirServico("CLOUD-HTTP");

        if (enderecoCloud == null) {
            System.err.println("[Erro] Datacenter HTTP não localizado.");
            return; //Encerra se não achaer
        }

        String[] partes = enderecoCloud.split(":");
        String ipCloud = partes[0];
        int portaCloud = Integer.parseInt(partes[1]);
        System.out.println("[Sistema] Datacenter encontrado em: http://" + enderecoCloud);

        //Autenticação.
        System.out.print("Usuario: ");
        String user = scanner.nextLine();
        System.out.print("Senha: ");
        String pass = scanner.nextLine();

        if(!autenticarUsuario(user, pass)){
            System.out.println("Login Negado.");
            return;
        }

        while(true){
            System.out.println("\n--- MENU DE RELATÓRIOS ---");
            System.out.println("1. Média Global de Temperatura");
            System.out.println("2. Alertas de Qualidade do Ar (PM2.5)");
            System.out.println("3. Nível Médio de Ruído");
            System.out.println("4. Log Recente (Últimos 5 dados)");
            System.out.println("5. Status da Rede (Qtd Sensores)");
            System.out.println("0. Sair");
            System.out.print("Escolha uma opção: ");

            String opcao = scanner.nextLine();
            if (opcao.equals("0")) {break;}
            solicitarRelatorioHttp(opcao, ipCloud, portaCloud);
        }

    }

    private static String descobrirServico(String nomeServico) {
        try (Socket socket = new Socket(IP_LOCALIZACAO, PORTA_LOCALIZACAO);
             PrintWriter out = new PrintWriter(socket.getOutputStream(), true);
             BufferedReader in = new BufferedReader(new InputStreamReader(socket.getInputStream()))) {

            out.println("LOCATE;" + nomeServico);
            String resposta = in.readLine();

            if ("NOT_FOUND".equals(resposta) || resposta == null) return null;
            return resposta;

        } catch (IOException e) {
            System.err.println("Erro na descoberta de serviço: " + e.getMessage());
            return null;
        }
    }

    private static boolean autenticarUsuario(String user, String pass){
        try (Socket socket = new Socket("localhost", PORTA_AUTH);
             PrintWriter out = new PrintWriter(socket.getOutputStream(), true);
             BufferedReader in = new BufferedReader(new InputStreamReader(socket.getInputStream()))) {
            out.println("CHECK;" + user + ";" + pass);
            return "AUTHORIZED".equals(in.readLine());
        } catch (IOException e) { return false; }
    }

    //Comunicação HTTP
    private static void solicitarRelatorioHttp(String comando, String ip, int porta) {
        try{
            URL url = new URL("http://" + ip + ":" + porta + "/relatorio");
            HttpURLConnection conn = ( HttpURLConnection) url.openConnection();

            //Configurações para métod POST de dados binários
            conn.setRequestMethod("POST");
            conn.setDoOutput(true);
            conn.setRequestProperty("Content-Type", "application/octet-stream");

            //Envia o objeto com integridade.
            try(ObjectOutputStream oos = new ObjectOutputStream(conn.getOutputStream())){
                oos.writeObject(new MensagemIntegridade(comando));
                oos.flush();
            }
            int responseCode = conn.getResponseCode();
            if(responseCode == HttpURLConnection.HTTP_OK){

                try(ObjectInputStream ois = new ObjectInputStream(conn.getInputStream())){
                    Object resposta = ois.readObject();

                    if(resposta instanceof MensagemIntegridade){
                        String texto = (String) ((MensagemIntegridade) resposta).getConteudo();
                        System.out.println("RELATÓRIO: " + texto);
                    }
                }
            } else{
                System.err.println("Erro HTTP: " + responseCode);
            }
        }catch(Exception e){
            System.err.println("Erro na comunicação Cloud: " + e.getMessage());
            e.printStackTrace();
        }

    }
}