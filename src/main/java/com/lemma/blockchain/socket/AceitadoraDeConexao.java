package com.lemma.blockchain.socket;

import com.lemma.blockchain.service.WalletService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.net.ServerSocket;
import java.net.Socket;
import java.util.List;

public class AceitadoraDeConexao extends Thread {

    private static final Logger log = LoggerFactory.getLogger(AceitadoraDeConexao.class);

    private final ServerSocket serverSocket;
    private final String serviceKey;
    private final List<Parceiro> subscribers;
    private final WalletService walletService;

    public AceitadoraDeConexao(int port, String serviceKey, List<Parceiro> subscribers, WalletService walletService) throws IOException {
        super("socket-acceptor");
        setDaemon(true);
        this.serverSocket = new ServerSocket(port);
        this.serviceKey = serviceKey;
        this.subscribers = subscribers;
        this.walletService = walletService;
    }

    public int getPort() {
        return serverSocket.getLocalPort();
    }

    @Override
    public void run() {
        while (!serverSocket.isClosed()) {
            Socket connection;

            try {
                connection = serverSocket.accept();
            } catch (IOException e) {
                if (!serverSocket.isClosed()) {
                    log.warn("socket: falha ao aceitar conexão ({})",
                            e.getClass().getSimpleName());
                }
                continue;
            }

            new SupervisoraDeConexao(connection, serviceKey, subscribers, walletService).start();
        }
    }

    public void close() {
        try {
            serverSocket.close();
        } catch (IOException e) {
            // Nada a fazer.
        }
    }
}
