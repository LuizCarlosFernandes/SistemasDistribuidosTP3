package localizacao;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.PrintWriter;
import java.net.ServerSocket;
import java.net.Socket;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public class ServidorLocalizacao {
    private static final int PORTA = 9000;

    //Nome de serviço/Lista de endereços (para balanceamento)
    private static final Map<String, List<String>> registroServicos = new HashMap<>();

    //Servico/Índice
    private static final Map<String, Integer> indiceBalanceamento = new  HashMap<>();


    public static void main(String[] args) {
        System.out.println("=== SERVIDOR DE LOCALIZAÇÃO INICIADO (Porta " + PORTA + ") ===");
        try(ServerSocket serverSocket = new ServerSocket(PORTA)) {
            while(true){
                Socket socket = serverSocket.accept();
                new Thread(new ManipuladorConexao(socket)).start();
            }
        }catch (IOException e){
            e.printStackTrace();
        }
    }

    private static class ManipuladorConexao implements Runnable{
        private Socket socket;

        public ManipuladorConexao(Socket socket){
            this.socket = socket;
        }

        @Override
        public void run(){
            try(BufferedReader in = new BufferedReader(new InputStreamReader(socket.getInputStream()));
                PrintWriter out = new PrintWriter(socket.getOutputStream(), true))
            {
                String mensagem = in.readLine();
                if(mensagem == null) return;

                String[] partes = mensagem.split(";");
                String comando = partes[0]; // REGISTER ou LOCATE


                synchronized (registroServicos){
                    if(comando.equals("REGISTER") && partes.length == 3) {
                        //REGISTER;NOME_DO_SERVIÇO;PORTA
                        String servico = partes[1];
                        String endereco = partes[2];

                        registroServicos.computeIfAbsent(servico, k -> new ArrayList<>()).add(endereco);
                        indiceBalanceamento.putIfAbsent(servico, 0);

                        System.out.println("[Localização] Serviço registrado: " + servico + " em " + endereco);
                        out.println("OK");
                    }else if(comando.equals("DEREGISTER") && partes.length == 3){
                        String servico = partes[1];
                        String endereco = partes[2];

                        List<String> enderecos = registroServicos.get(servico);
                        if(enderecos != null && enderecos.remove(endereco)){
                            System.out.println("[Localização] Serviço REMOVIDO: " + servico + " em " + endereco);
                            // Opcional: Remover a chave se a lista ficar vazia
                            if(enderecos.isEmpty()){
                                registroServicos.remove(servico);
                            }
                        }
                    } else if(comando.equals("LOCATE") && partes.length == 2){
                        String servico = partes[1];
                        List<String> enderecos = registroServicos.get(servico);

                        if(enderecos != null && !enderecos.isEmpty()){
                            //ROUND ROBIN para balancear ou listar réplicas
                            int index = indiceBalanceamento.get(servico);
                            String alvo = enderecos.get(index % enderecos.size());
                            indiceBalanceamento.put(servico, index + 1);

                            out.println(alvo);
                            //System.out.println("[Localicação] Entregue " + alvo + "  para serviço " + servico);
                        }else{
                            out.println("NOT_FOUND");
                        }
                    } else if(comando.equals("LOCATE_ALL") && partes.length == 2){
                        //Retorna todos os enderecos
                        String servico = partes[1];
                        List<String> enderecos = registroServicos.get(servico);
                        if(enderecos != null) out.println(String.join(",", enderecos));
                        else out.println("NOT_FOUND");
                    }
                }
            }catch(IOException e){
                e.printStackTrace();
            }
        }
    }
}
