package com.lemma.blockchain.socket;

import com.lemma.blockchain.service.WalletService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.ObjectInputStream;
import java.io.ObjectOutputStream;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.List;

public class SupervisoraDeConexao extends Thread {

    private static final Logger log = LoggerFactory.getLogger(SupervisoraDeConexao.class);

    static final int SUBSCRIBE_TIMEOUT_MILLIS = 5000;

    private final Socket connection;
    private final String serviceKey;
    private final List<Parceiro> subscribers;
    private final WalletService walletService;

    public SupervisoraDeConexao(
            Socket connection,
            String serviceKey,
            List<Parceiro> subscribers,
            WalletService walletService
    ) {
        super("socket-connection");
        setDaemon(true);
        this.connection = connection;
        this.serviceKey = serviceKey;
        this.subscribers = subscribers;
        this.walletService = walletService;
    }

    @Override
    public void run() {
        Parceiro partner = null;
        boolean subscribed = false;

        try {
            connection.setSoTimeout(SUBSCRIBE_TIMEOUT_MILLIS);

            ObjectOutputStream transmitter =
                    new ObjectOutputStream(connection.getOutputStream());
            transmitter.flush();

            ObjectInputStream receiver =
                    new ObjectInputStream(connection.getInputStream());
            receiver.setObjectInputFilter(Parceiro.INPUT_FILTER);

            partner = new Parceiro(connection, receiver, transmitter);

            // Primeira mensagem: autenticação e finalidade da conexão.
            Comunicado first = partner.read();

            if (!(first instanceof PedidoDeAssinatura request)
                    || !keyMatches(request.getServiceKey())) {
                log.warn("socket: conexão recusada (mensagem inválida ou chave incorreta)");
                return;
            }

            if (request.isSubscribe()) {
                // Conexão persistente para receber notificações.
                connection.setSoTimeout(0);

                synchronized (subscribers) {
                    subscribers.add(partner);
                }

                subscribed = true;
                log.info("socket: assinatura aceita");

                while (true) {
                    partner.read();
                }

            } else {
                // Conexão pontual para verificar uma carteira.
                Comunicado comunicado = partner.read();

                if (comunicado instanceof PedidoDeVerificacaoDeCarteira pedido) {
                    boolean exists = walletService.walletExists(
                            pedido.getEthereumAddress()
                    );

                    partner.send(new RespostaDeVerificacaoDeCarteira(exists));

                    log.info("socket: verificação de carteira respondida");
                } else {
                    log.warn("socket: solicitação de verificação inválida");
                }
            }

        } catch (Exception e) {
            log.warn("socket: conexão encerrada ({})",
                    e.getClass().getSimpleName());

        } finally {
            if (subscribed && partner != null) {
                synchronized (subscribers) {
                    subscribers.remove(partner);
                }
            }

            if (partner != null) {
                partner.close();
            } else {
                closeQuietly();
            }
        }
    }

    private boolean keyMatches(String received) {
        if (received == null) {
            return false;
        }

        return MessageDigest.isEqual(
                received.getBytes(StandardCharsets.UTF_8),
                serviceKey.getBytes(StandardCharsets.UTF_8)
        );
    }

    private void closeQuietly() {
        try {
            connection.close();
        } catch (Exception e) {
            // Nada a fazer.
        }
    }
}
