
package sensor;
import leitura.LeituraSensor;
import leitura.MensagemIntegridade;

import java.io.*;
import java.net.DatagramPacket;
import java.net.DatagramSocket;
import java.net.InetAddress;
import java.net.Socket;
import java.util.Random;

public class DispositivoSensor {

    private static final int TEMPO_EXECUCAO_MS = 5 * 60 * 1000;
    private static final String ID_DISPOSITIVO = "Sensor-" + new Random().nextInt(1000);

    //Senha para simulação
    private static final String LOGIN_SENSOR = "sensor";
    private static final String SENHA_SENSOR = "sensorPass";

    private static final String IP_LOCALIZACAO = "localhost";
    private static final int PORTA_LOCALIZACAO = 9000;

    private static final int PORTA_AUTH = 9001; // Fixo para simplificar, mas poderia ser via Discovery

    public static void main(String[] args){
        System.out.println("Iniciando dispositivos: " + ID_DISPOSITIVO);

        //Autentica antes de tudo
        if(!autenticarSensor()){
            System.err.println("Falha na autenticação");
            return;//Finaliza
        }

        try{
            DatagramSocket socket = new DatagramSocket();
            Random random = new Random();
            long inicio = System.currentTimeMillis();
            int contadorCiclos = 0;


            // Variáveis de endereço da borda
            InetAddress enderecoBorda = null;
            int portaBorda = 0;


            // Busca inicial
            String enderecoAlvo = descobrirBorda();
            if(enderecoAlvo != null){
                String[] partes = enderecoAlvo.split(":");
                enderecoBorda = InetAddress.getByName(partes[0]);
                portaBorda = Integer.parseInt(partes[1]);
                System.out.println("[Sensor] Redirecionado para Borda: " + enderecoBorda + ":" + portaBorda);
            }

            //Loop de 5 minutos;
            while(System.currentTimeMillis() - inicio < TEMPO_EXECUCAO_MS){


                //A cada 5 envios verifica se está tudo correto
                //Caso algo de errado seja encontrado, procura por réplicas.

                if(contadorCiclos % 5 == 0 || enderecoBorda == null){
                    String novoEnd = descobrirBorda();
                    if(novoEnd != null && !novoEnd.equals("NOT_FOUND")){
                        String[] partes = novoEnd.split(":");
                        enderecoBorda = InetAddress.getByName(partes[0]);
                        portaBorda = Integer.parseInt(partes[1]);
                        System.out.println("Atualizando rota para borda: " + portaBorda);
                    }
                }
                if(enderecoBorda != null) {
                    LeituraSensor leitura = gerarLeituraSimulada(random);

                    // INTEGRIDADE
                    MensagemIntegridade msgSegura = new MensagemIntegridade(leitura);

                    ByteArrayOutputStream baos = new ByteArrayOutputStream();
                    ObjectOutputStream oos = new ObjectOutputStream(baos);
                    oos.writeObject(msgSegura);
                    oos.flush();
                    byte[] dados = baos.toByteArray();

                    DatagramPacket pacote = new DatagramPacket(dados, dados.length, enderecoBorda, portaBorda);
                    socket.send(pacote);
                    System.out.print("."); // Feedback visual de envio
                } else {
                    System.err.println("[Erro] Nenhuma borda disponível.");
                }

                contadorCiclos++;
                Thread.sleep(2000 + random.nextInt(1000)); // 2 a 3 segundos
            }
            socket.close();
            System.out.println("\nFim da simulação.");

        }catch(Exception e){
        System.err.println("Erro no sensor: " + e.getMessage());
        e.printStackTrace();
        }
    }

    private static boolean autenticarSensor(){
        System.out.println("[AUTH] Solicitando permissão...");
        // Descobre onde está o Auth (fixo)
        try (Socket socket = new Socket("localhost", PORTA_AUTH);
             PrintWriter out = new PrintWriter(socket.getOutputStream(), true);
             BufferedReader in = new BufferedReader(new InputStreamReader(socket.getInputStream()))) {

            // Protocolo: CHECK;USER;PASS
            out.println("CHECK;"+ LOGIN_SENSOR +  ";" + SENHA_SENSOR);
            String resp = in.readLine();
            if("AUTHORIZED".equals(resp)){
                System.out.println("[Auth] " + ID_DISPOSITIVO + " Autenticado com sucesso.");
                return true;
            }
        } catch (IOException e) {
            System.err.println("[Auth] Erro ao conectar: " + e.getMessage());
        }
        return false;
    }

    //Consulta o servidor de localização em busca da Borda
    private static String descobrirBorda() {
        try (Socket socket = new Socket(IP_LOCALIZACAO, PORTA_LOCALIZACAO);
             PrintWriter out = new PrintWriter(socket.getOutputStream(), true);
             BufferedReader in = new BufferedReader(new InputStreamReader(socket.getInputStream()))) {

            out.println("LOCATE;BORDA");
            String resposta = in.readLine();

            if ("NOT_FOUND".equals(resposta)) return null;
            return resposta; // Retorna "IP:PORTA"

        } catch (IOException e) {
            System.err.println("Erro na descoberta de serviço: " + e.getMessage());
            return null;
        }
    }

    private static LeituraSensor gerarLeituraSimulada(Random r) {
        // Chance de 30% de ocorrer um evento crítico (surto) em alguma métrica
        boolean surto = r.nextDouble() < 0.30;

        double temp, umid, co2, co, no2, so2, pm25, pm10, ruido, uv;

        if (!surto) {
            temp = 22 + r.nextDouble() * 8;
            umid = 40 + r.nextDouble() * 20;
            co2 = 350 + r.nextDouble() * 300;
            co = 0.5 + r.nextDouble() * 2.0;
            no2 = 0.01 + r.nextDouble() * 0.05;
            so2 = 0.00 + r.nextDouble() * 0.02;
            pm25 = 5 + r.nextDouble() * 15;
            pm10 = 10 + r.nextDouble() * 15;
            ruido = 40 + r.nextDouble() * 20;
            uv = r.nextDouble() * 5;
        } else {
            // Gera um pico alto em UM ou DOIS parâmetros aleatórios
            temp = 25 + r.nextDouble() * 5;
            umid = 50;
            uv = 3;

            pm25 = 15;
            pm10 = 20;

            co = 1.0;
            co2 = 500;
            no2 = 0.05;
            so2 = 0.01;

            ruido = 60;

            if (r.nextDouble() < 0.10) {
                int cenario = r.nextInt(5);
                switch (cenario) {
                    case 0: // Onda de Calor e UV Extremo
                        temp = 36 + r.nextDouble() * 6;
                        uv = 9 + r.nextDouble() * 4;
                        break;
                    case 1: // Ar Seco (Risco de Incêndio)
                        umid = 10 + r.nextDouble() * 9;
                        temp = 30 + r.nextDouble() * 5;
                        break;
                    case 2: // Poluição Industrial (Partículas + Enxofre)
                        pm25 = 40 + r.nextDouble() * 50;
                        pm10 = 60 + r.nextDouble() * 50;
                        so2 = 0.06 + r.nextDouble() * 0.1;
                        break;
                    case 3: // Tráfego Intenso (Gases Tóxicos)
                        co = 10 + r.nextDouble() * 5;
                        no2 = 0.3 + r.nextDouble() * 0.3;
                        co2 = 1100 + r.nextDouble() * 200;
                        break;
                    case 4: // Poluição Sonora Urbana
                        ruido = 90 + r.nextDouble() * 30;
                        break;
                }
            }
        }
        return new LeituraSensor(
                ID_DISPOSITIVO,
                co2, co, no2, so2,
                pm25, pm10,
                temp, umid,
                uv, ruido
        );

    }
}
