package cloud;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpHandler;
import com.sun.net.httpserver.HttpServer;
import leitura.LeituraSensor;
import leitura.MensagemIntegridade;

import java.io.*;
import java.net.InetSocketAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.util.List;
import java.util.stream.Collectors;

public class ServidorDatacenter{
        //Funcionamento hibrido (TCP E HTTP)
        //Biblioteca HTTPSERVER do java
    private static final int PORTA_TCP_BORDA = 6789; // Para Borda (Socket)
    private static final int PORTA_HTTP_CLIENTE = 8080; // Para Cliente (HTTP)


    private static final String IP_LOCALIZACAO = "localhost";
    private static final int PORTA_LOCALIZACAO = 9000;

    public static void main(String[] args) {
        System.out.println("=== CLOUD INICIADA ===");

        //Registra serviço de recepção de dados (TCP) para a Borda
        registrarServico("CLOUD", "localhost:" + PORTA_TCP_BORDA);


        //Registra serviço HTTP para o Cliente
        registrarServico("CLOUD-HTTP", "localhost:" + PORTA_HTTP_CLIENTE);

        new Thread(() -> {
            try (ServerSocket serverSocket = new ServerSocket(PORTA_TCP_BORDA)) {
                System.out.println("[Cloud] Ouvindo Borda na porta TCP " + PORTA_TCP_BORDA);
                while (true) {
                    Socket socket = serverSocket.accept();
                    new Thread(new ManipuladorBorda(socket)).start();
                }
            } catch (IOException e) {
                e.printStackTrace();
            }
        }).start();

        // Servidor HTTP para atender Clientes
        try {
            HttpServer server = HttpServer.create(new InetSocketAddress(PORTA_HTTP_CLIENTE), 0);
            server.createContext("/relatorio", new RelatorioHttpHandler());
            server.setExecutor(null); // cria um executor padrão
            server.start();
            System.out.println("[Cloud] Servidor HTTP iniciado na porta " + PORTA_HTTP_CLIENTE);
        } catch (IOException e) {
            System.err.println("Erro ao iniciar servidor HTTP: " + e.getMessage());
        }
    }

    // --- HANDLER HTTP (CLIENTE) ---
    static class RelatorioHttpHandler implements HttpHandler {
        @Override
        public void handle(HttpExchange exchange) throws IOException {
            if ("POST".equals(exchange.getRequestMethod())) {
                InputStream is = exchange.getRequestBody();

                // Variável para armazenar a resposta antes de enviar
                byte[] dadosResposta = null;

                try {
                    //LER O PEDIDO DO CLIENTE
                    ObjectInputStream ois = new ObjectInputStream(is);
                    Object recebido = ois.readObject();

                    if (recebido instanceof MensagemIntegridade) {
                        MensagemIntegridade msg = (MensagemIntegridade) recebido;
                        String comando = (String) msg.getConteudo();

                        System.out.println("[Cloud-HTTP] Comando recebido: " + comando);

                        // PROCESSAR (Buscar no DB)
                        List<LeituraSensor> dados = buscarDeQualquerBanco();
                        String respostaTexto = processarRelatorio(comando, dados);

                        //  SERIALIZAR PARA A MEMÓRIA (BUFFER)
                        ByteArrayOutputStream baos = new ByteArrayOutputStream();
                        ObjectOutputStream oos = new ObjectOutputStream(baos);

                        // Empacota e escreve no buffer
                        oos.writeObject(new MensagemIntegridade(respostaTexto));
                        oos.flush();
                        oos.close(); // Fecha o serializador para garantir que todos bytes foram pro baos

                        dadosResposta = baos.toByteArray();
                    }
                } catch (Exception e) {
                    e.printStackTrace();
                    String erro = "Erro no processamento: " + e.getMessage();
                    dadosResposta = erro.getBytes(); // Fallback simples em caso de erro
                    exchange.sendResponseHeaders(500, dadosResposta.length);
                    try (OutputStream os = exchange.getResponseBody()) {
                        os.write(dadosResposta);
                    }
                    return;
                }

                //ENVIAR RESPOSTA HTTP
                if (dadosResposta != null) {
                    // Define o tipo de conteúdo
                    exchange.getResponseHeaders().set("Content-Type", "application/octet-stream");

                    exchange.sendResponseHeaders(200, dadosResposta.length);

                    try (OutputStream os = exchange.getResponseBody()) {
                        os.write(dadosResposta);
                    }
                    System.out.println("[Cloud-HTTP] Resposta enviada com sucesso (" + dadosResposta.length + " bytes).");
                }

            } else {
                String msg = "Apenas POST permitido";
                exchange.sendResponseHeaders(405, msg.length());
                try (OutputStream os = exchange.getResponseBody()) {
                    os.write(msg.getBytes());
                }
            }
        }
    }


    // --- MANIPULADOR TCP (BORDA) ---
    private static class ManipuladorBorda implements Runnable {
        private Socket socket;
        public ManipuladorBorda(Socket socket) { this.socket = socket; }

        @Override
        public void run() {
            try (ObjectInputStream ois = new ObjectInputStream(socket.getInputStream())) {
                Object recebido = ois.readObject();
                if(recebido instanceof MensagemIntegridade) {
                    Object conteudo = ((MensagemIntegridade) recebido).getConteudo();
                    if(conteudo instanceof LeituraSensor) {
                        LeituraSensor leitura = (LeituraSensor) conteudo;
                        System.out.println("[Cloud] Recebido ID via TCP: " + leitura.getIdDispositivo());
                        enviarParaTodosBancos(leitura);
                    }
                }
            } catch (Exception e) {}
        }
    }

        // --- ESTRATEGIA DE REPLICAÇÃO ROWA(READ ONE WRITE ALL) ---
        //Write all
        private static void enviarParaTodosBancos(LeituraSensor leitura){
            String listaDBs = descobrirTodosServicos("DATABASE");
            if(listaDBs == null || "NOT_FOUND".equals(listaDBs)) {return;}


            //ip1:porta1,ip2:porta2.....
            String[] enderecos = listaDBs.split(",");
            for(String endereco : enderecos) {
                try(Socket s = conectarServico(endereco);
                    ObjectOutputStream out = new ObjectOutputStream(s.getOutputStream());
                    ObjectInputStream in = new ObjectInputStream(s.getInputStream())){

                    out.writeObject("INSERT");
                    //Envio com integridade ao DB
                    out.writeObject(new MensagemIntegridade(leitura));
                    in.readObject(); //OK
                } catch (Exception e) {
                    System.err.println("[Cloud] Falha ao gravar na réplica " + endereco + " (Simulação de Falha DB)");
                }
            }
        }
        //Read ONE
        private static List<LeituraSensor> buscarDeQualquerBanco(){
            String listaDBs = descobrirTodosServicos("DATABASE");
            if(listaDBs == null ) {return List.of();}

            String[] enderecos = listaDBs.split(",");
            for(String endereco : enderecos){
                try (Socket s = conectarServico(endereco);
                     ObjectOutputStream out = new ObjectOutputStream(s.getOutputStream());
                     ObjectInputStream in = new ObjectInputStream(s.getInputStream())) {

                    out.writeObject("SELECT_ALL");
                    // DB retorna lista
                    return (List<LeituraSensor>) in.readObject();

                } catch (Exception e) {
                    System.err.println("[Cloud] Réplica " + endereco + " indisponível. Tentando próxima...");
                }
            }
            return List.of(); // Se todos falharem
        }

        private static String processarRelatorio(String comando,List<LeituraSensor> bancoDeDados){
            if(bancoDeDados.isEmpty())
                return "Base de dados vazia. Aguarde dados dos sensores";

            switch (comando) {
                case "1": //Média temperatura global.
                    double mediaTemp = bancoDeDados.stream().mapToDouble(LeituraSensor::getTemperatura).average().orElse(0);
                    return ">>> RELATÓRIO 1: Temperatura Média Global: "
                            + String.format("%.2f", mediaTemp) + " °C";

                case "2": // Índice de Poluição Crítica (PM2.5 > 50)
                    long qtdCritica = bancoDeDados.stream().filter(l -> l.getPm25() > 50).count();
                    return ">>> RELATÓRIO 2: Ocorrências de ar perigoso (PM2.5 > 50): "
                            + qtdCritica + " registros.";

                case "3": //Média de Ruído Urbano
                    double mediaRuido = bancoDeDados.stream().mapToDouble(LeituraSensor::getRuido).average().orElse(0.0);
                    return ">>> RELATÓRIO 3: Nível médio de ruído urbano: "
                            + String.format("%.2f", mediaRuido) + " dB";

                case "4": //Últimas 5 leituras recebidas (Log)
                    List<LeituraSensor> ultimas = bancoDeDados.stream()
                            .skip(Math.max(0, bancoDeDados.size() - 5))
                            .collect(Collectors.toList());
                    StringBuilder sb = new StringBuilder(">>> RELATÓRIO 4 - Últimos registros:\n");
                    for (LeituraSensor l : ultimas) {
                        sb.append("ID: ").append(l.getIdDispositivo())
                                .append(" | CO2: ").append(String.format("%.1f", l.getCO2())).append("\n");
                    }
                    return sb.toString();

                case "5": //Status da Rede (Contagem de dispositivos únicos)
                    long dispositivosUnicos = bancoDeDados.stream().map(LeituraSensor::getIdDispositivo).distinct().count();
                    return ">>> RELATÓRIO 5: Total de dispositivos ativos na rede: " + dispositivosUnicos;

                default:
                    return "Comando não reconhecido.";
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

        private static String descobrirTodosServicos(String servico){
            try(Socket socket = new Socket(IP_LOCALIZACAO, PORTA_LOCALIZACAO);
                PrintWriter out = new PrintWriter(socket.getOutputStream(), true);
                BufferedReader in = new BufferedReader(new InputStreamReader(socket.getInputStream()))){
                out.println("LOCATE_ALL;" +  servico);
                return in.readLine();
            } catch (IOException e) { return null;}
        }

    private static Socket conectarServico(String endereco) throws IOException {
            String[] partes = endereco.split(":");
            return new Socket(partes[0], Integer.parseInt(partes[1]));
        }
}