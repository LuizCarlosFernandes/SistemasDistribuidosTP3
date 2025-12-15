package edge;

import leitura.LeituraSensor;
import leitura.MensagemIntegridade;

import java.io.*;
import java.net.DatagramPacket;
import java.net.DatagramSocket;
import java.net.Socket;
import java.time.LocalDateTime;
import java.util.Scanner;

public class ServidorBorda {

    //Porta padrão, caso o usuário inicie sem digitar nada.
    private static int PORTA_UDP_ESCUTA = 9876;

    private static final String IP_LOCALIZACAO = "localhost";
    private static final int PORTA_LOCALIZACAO = 9000;


    //Replicação passiva stateless com round Robin
    public static void main(String [] args){
        Scanner scanner = new Scanner(System.in);
        System.out.println("==== CONFIGURAÇÃO INICIAL DA BORDA ====");
        System.out.print("Digite a porta UDP para esta réplica (ex: 9876, 9877, 9878): ");

        try {
            PORTA_UDP_ESCUTA = scanner.nextInt();
        } catch (Exception e) {
            System.err.println("Entrada inválida. Usando porta padrão " + PORTA_UDP_ESCUTA);
        }

        System.out.println("=== SERVIDOR DE BORDA INICIADO ===");

        //Registrando no servidor de localização
        registrarServico("BORDA", "localhost:" + PORTA_UDP_ESCUTA);

        //Remoção após serviço ser desligado.
        Runtime.getRuntime().addShutdownHook(new Thread(() -> {
            System.out.println("\nEncerrando Borda... Removendo registro do servidor.");
            desregistrarServico("BORDA", "localhost:" + PORTA_UDP_ESCUTA);
        }));

        System.out.println("Aguardando sensores na porta UDP " + PORTA_UDP_ESCUTA);
        try(DatagramSocket socketUDP = new DatagramSocket(PORTA_UDP_ESCUTA)){
            byte[] buffer = new byte[4098];//Buffer grande pra garantir que objeto caiba.
            while(true){
                //Receber pacote UDP.
                DatagramPacket packetUDP = new DatagramPacket(buffer, buffer.length);
                socketUDP.receive(packetUDP);

                //Desserializar objeto recebido.
                try(ByteArrayInputStream bais = new ByteArrayInputStream(packetUDP.getData());
                    ObjectInputStream ois = new ObjectInputStream(bais)){

                    //Recebe o wrapper de identidade (checksum)
                    Object recebido = ois.readObject();
                    if(recebido instanceof MensagemIntegridade){
                        MensagemIntegridade msgSegura = (MensagemIntegridade)recebido;

                        //Lança exceção se falhar.
                        LeituraSensor leitura = (LeituraSensor) msgSegura.getConteudo();

                        //Auth básica pelo ID do sensor
                        if(!autenticarSensor(leitura.getIdDispositivo())){
                            System.out.println("[Auth] Sensor " + leitura.getIdDispositivo() + " rejeitado.");
                            continue; //Ignora se não autenticado
                        }

                        salvarCacheLocal(leitura);

                        //Analisa se ocorreram mudanças bruscas e mostra na tela
                        verificarAlertas(leitura);

                        //Encaminha para nuvem.
                        repassarParaNuvem(leitura);
                    }

                } catch(SecurityException e){
                    System.err.println(">>> [ERRO INTEGRIDADE] Pacote corrompido descartado! <<<");
                } catch (ClassNotFoundException | IOException e) {
                    System.err.println("Erro ao processar pacote: " + e.getMessage());
                }
            }
        } catch(Exception e){
            e.printStackTrace();
        }
    }

    //Salva novo serviço no servidor de localização
    private static void registrarServico(String nome, String endereco) {
        try (Socket socket = new Socket(IP_LOCALIZACAO, PORTA_LOCALIZACAO);
             PrintWriter out = new PrintWriter(socket.getOutputStream(), true);
             BufferedReader in = new BufferedReader(new InputStreamReader(socket.getInputStream()))) {

            // Protocolo: REGISTER;NOME;IP:PORTA
            out.println("REGISTER;" + nome + ";" + endereco);
            String resposta = in.readLine();
            System.out.println("[Discovery] Registro no servidor de localização: " + resposta);

        } catch (IOException e) {
            System.err.println("[ERRO] Falha ao contatar Servidor de Localização: " + e.getMessage());
        }
    }

    // Envia o comando DEREGISTER para o servidor de localização
    private static void desregistrarServico(String nome, String endereco) {
        try (Socket socket = new Socket(IP_LOCALIZACAO, PORTA_LOCALIZACAO);
             PrintWriter out = new PrintWriter(socket.getOutputStream(), true)) {

            // Protocolo: DEREGISTER;NOME;IP:PORTA
            out.println("DEREGISTER;" + nome + ";" + endereco);

        } catch (IOException e) {
            // Como o programa já está fechando, apenas imprimimos o erro
            System.err.println("Erro ao desregistrar serviço: " + e.getMessage());
        }
    }

    private static String descobrirServico(String nome) {
        try (Socket s = new Socket(IP_LOCALIZACAO, PORTA_LOCALIZACAO);
             PrintWriter out = new PrintWriter(s.getOutputStream(), true);
             BufferedReader in = new BufferedReader(new InputStreamReader(s.getInputStream()))) {
            out.println("LOCATE;" + nome);
            return in.readLine();
        } catch (IOException e) { return null; }
    }

    //aceita qualquer sensor que comece com "Sensor-"
    private static boolean autenticarSensor(String idDispositivo) {
        return idDispositivo.startsWith("Sensor-");
    }

    // Salva num arquivo de texto para simular persistência local
    private static void salvarCacheLocal(LeituraSensor leitura) {
        String nomeArquivo = "cache_borda_" + PORTA_UDP_ESCUTA + ".txt";
        try (FileWriter fw = new FileWriter(nomeArquivo, true);
             PrintWriter pw = new PrintWriter(fw)) {
            pw.println(LocalDateTime.now() + " | " + leitura.toString());
        } catch (IOException e) {
            System.err.println("[Cache] Erro ao salvar localmente: " + e.getMessage());
        }
    }

    //Verificação de alertas
    private static void verificarAlertas(LeituraSensor leitura) {
        boolean alerta = false;

        // Monta uma mensagem de alerta acumulativa
        StringBuilder msg = new StringBuilder();
        msg.append(">>> [ALERTA CRÍTICO] ").append(leitura.getIdDispositivo()).append(" detectou: ");

        // 1. Clima (Temp e Umidade)
        if (leitura.getTemperatura() > 35.0) {
            msg.append("\n    - CALOR EXCESSIVO: ").append(String.format("%.1f", leitura.getTemperatura())).append("°C");
            alerta = true;
        }
        if (leitura.getUmidade() < 20.0) {
            msg.append("\n    - AR MUITO SECO: ").append(String.format("%.0f", leitura.getUmidade())).append("% (Risco de incêndio)");
            alerta = true;
        }
        else if (leitura.getUmidade() > 90.0) {
            msg.append("\n    - UMIDADE EXTREMA: ").append(String.format("%.0f", leitura.getUmidade())).append("%");
            alerta = true;
        }

        // 2. Gases Tóxicos
        if (leitura.getCO2() > 1000.0) {
            msg.append("\n    - CO2 ALTO: ").append(String.format("%.0f", leitura.getCO2())).append(" ppm (Má ventilação)");
            alerta = true;
        }
        if (leitura.getCO() > 9.0) {
            msg.append("\n    - MONÓXIDO DE CARBONO: ").append(String.format("%.1f", leitura.getCO())).append(" ppm (PERIGO DE VIDA)");
            alerta = true;
        }
        if (leitura.getNO2() > 0.2) {
            msg.append("\n    - NO2 ALTO: ").append(String.format("%.2f", leitura.getNO2())).append(" ppm");
            alerta = true;
        }
        if (leitura.getSO2() > 0.05) {
            msg.append("\n    - SO2 (ENXOFRE): ").append(String.format("%.2f", leitura.getSO2())).append(" ppm");
            alerta = true;
        }

        // 3. Partículas e Poeira
        if (leitura.getPm25() > 35.0) {
            msg.append("\n    - POLUIÇÃO FINA (PM2.5): ").append(String.format("%.1f", leitura.getPm25())).append(" ug/m3");
            alerta = true;
        }
        if (leitura.getPm10() > 50.0) {
            msg.append("\n    - POEIRA INTENSA (PM10): ").append(String.format("%.1f", leitura.getPm10())).append(" ug/m3");
            alerta = true;
        }

        // 4. Fatores Físicos (UV e Ruído)
        if (leitura.getRadiacaoUV() > 8.0) {
            msg.append("\n    - RADIAÇÃO UV PERIGOSA: Índice ").append(String.format("%.1f", leitura.getRadiacaoUV()));
            alerta = true;
        }
        if (leitura.getRuido() > 85.0) {
            msg.append("\n    - POLUIÇÃO SONORA: ").append(String.format("%.1f", leitura.getRuido())).append(" dB (Dano auditivo)");
            alerta = true;
        }

        // Só imprime no terminal SE houver algum alerta
        if (alerta) {
            msg.append("\n------------------------------------------------");
            System.out.println(msg.toString());
        }
    }

    //Conecta TCP com a cloud
    private static void repassarParaNuvem(LeituraSensor leitura){
        String enderecoCloud = descobrirServico("CLOUD");
        if(enderecoCloud != null && "NOT_FOUND".equals(enderecoCloud)){
            System.err.println("[Edge] Datacenter não encontrado.");
            return;
        }

        String []partes = enderecoCloud.split(":");

        try(Socket socketTCP = new Socket(partes[0], Integer.parseInt(partes[1]));
            ObjectOutputStream out = new ObjectOutputStream(socketTCP.getOutputStream())){

            //Reencapsula mensagem com checksum
            out.writeObject(new MensagemIntegridade(leitura));
            out.flush();
            System.out.println("[Edge] -> Encaminhado para Datacenter TCP");
        } catch(Exception e){
            System.err.println("[ERRO] não foi possivel conectar-se com o Datacenter: " + e.getMessage());
        }
    }
}
