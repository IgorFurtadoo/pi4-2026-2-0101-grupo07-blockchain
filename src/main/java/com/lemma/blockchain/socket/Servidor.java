package com.lemma.blockchain.socket;

import com.lemma.blockchain.socket.Comunicado;
import com.lemma.blockchain.socket.ComunicadoDeDesligamento;
import com.lemma.blockchain.socket.AvisoDeTaskConcluida;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.Iterator;
import java.util.List;

/**
 * Envia uma mensagem a todos os assinantes do canal de socket (CT27). Corresponde ao
 * laço do comando "desativar" do Servidor do exemplo do professor, que percorre a
 * lista de usuários sob synchronized.
 *
 * Sincroniza no mesmo objeto que a SupervisoraDeConexao: a própria lista subscribers.
 * Nunca lança exceção para quem chama.
 */
public class Servidor {

    private static final Logger log = LoggerFactory.getLogger(Servidor.class);

    private final List<Parceiro> subscribers;

    public Servidor(List<Parceiro> subscribers) {
        this.subscribers = subscribers;
    }

    /** Envia a todos; quem falhar é removido e fechado. Sem confirmação e sem retentativa. */
    public void broadcast(Comunicado message) {
        try {
            int delivered = 0;
            synchronized (subscribers) {
                Iterator<Parceiro> iterator = subscribers.iterator();
                while (iterator.hasNext()) {
                    Parceiro partner = iterator.next();
                    try {
                        partner.send(message);
                        delivered++;
                    } catch (Exception e) {
                        iterator.remove();
                        partner.close();
                    }
                }
            }
            String taskId = message instanceof AvisoDeTaskConcluida notice ? notice.getTaskId() : "-";
            log.info("socket: {} assinante(s) avisado(s) (taskId={})", delivered, taskId);
        } catch (RuntimeException e) {
            log.warn("socket: falha no aviso ({})", e.getClass().getSimpleName());
        }
    }

    /** Desligamento limpo: envia ComunicadoDeDesligamento a todos e fecha todas as conexões. */
    public void shutdown() {
        synchronized (subscribers) {
            ComunicadoDeDesligamento notice = new ComunicadoDeDesligamento();
            for (Parceiro partner : subscribers) {
                try {
                    partner.send(notice);
                } catch (Exception e) {
                    // vai fechar de qualquer jeito
                }
                partner.close();
            }
            subscribers.clear();
        }
    }
}
