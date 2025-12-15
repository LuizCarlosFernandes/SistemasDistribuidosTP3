package leitura;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.ObjectOutputStream;
import java.io.Serializable;
import java.util.zip.CRC32;

public class MensagemIntegridade implements Serializable {
    private Object conteudo;
    private long checksum;

    public MensagemIntegridade(Object conteudo){
        this.conteudo = conteudo;
        this.checksum = calcularChecksum(conteudo);
    }

    //Verifica checksum e retorna conteudo.
    public Object getConteudo() throws SecurityException{
        if(this.checksum != calcularChecksum(this.conteudo)){
            throw new SecurityException("Erro de integridade: checksum inválido.");
        }
        return conteudo;
    }
    private long calcularChecksum(Object obj) {
        try (ByteArrayOutputStream baos = new ByteArrayOutputStream();
             ObjectOutputStream oos = new ObjectOutputStream(baos)) {
            oos.writeObject(obj);
            oos.flush();
            CRC32 crc = new CRC32();
            crc.update(baos.toByteArray());
            return crc.getValue();
        } catch (IOException e) {
            return 0;
        }
    }
}
