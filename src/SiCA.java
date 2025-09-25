import java.io.*;
import java.net.*;
import java.util.Scanner;

/**
 * Sistema de Compartilhamento de Arquivos (SiCA)
 * Implementação em Java usando sockets TCP.
 * Cliente e Servidor em um único arquivo.
 *
 * Faculdade: Pontifícia Universidade Católica de Goiás
 * Aluno: Italo Rocha Oliveira
 * Atividade: Entrega de atividade do fórum avaliativo para conclusão da disciplina Desenvolvimento de Software Cliente/Servidor
 * Data: 24/09/2025
 * Local: Goiânia/Goiás
 */
public class SiCA {

    // Porta TCP onde o servidor vai escutar conexões
    private static final int PORT = 5000;

    // Diretório base do servidor onde arquivos serão armazenados
    private static final String SERVER_DIR = "assets";

    // Diretório base do servidor onde arquivos serão armazenados após download para o cliente
    private static final String PATH_DOWNLOADS = "assets/downloads";

    // Endereço IP do servidor, usado pelo cliente para se conectar. IP teste, localhost
    private static final String SERVER_ADDRESS = "127.0.0.1";

    public static void main(String[] args) {
        try {
            // Testa se a porta está disponível para abrir o servidor
            ServerSocket testServer = new ServerSocket(PORT);
            testServer.close(); // fecha imediatamente, só testamos
            // Se chegou aqui, é porque não havia servidor rodando
            runServer();
        } catch (BindException e) {
            // Porta já em uso => servidor já existe
            runClient();
        } catch (IOException e) {
            e.printStackTrace();
        }
    }

    /**
     * Método que inicia o servidor e aceita múltiplos clientes.
     * Cada cliente é tratado em uma thread separada. A thread é para tarefas multi-processos, onde pode-se tratar os dados em processos diferente
     */
    private static void runServer() {
        try {
            // Cria diretório base se não existir
            File dir = new File(SERVER_DIR); 
            if (!dir.exists()) dir.mkdirs();

            File dirDownloads = new File(PATH_DOWNLOADS); 
            if (!dirDownloads.exists()) dirDownloads.mkdirs();

            // Cria o socket do servidor que escuta na porta definida
            ServerSocket serverSocket = new ServerSocket(PORT);
            System.out.println("Servidor iniciado na porta " + PORT);

            // Loop infinito para aceitar múltiplos clientes
            while (true) {
                Socket clientSocket = serverSocket.accept(); // espera conexão
                System.out.println("Cliente conectado: " + clientSocket.getInetAddress());

                // Cria thread para tratar cada cliente separadamente
                new Thread(() -> handleClient(clientSocket)).start();

                // condição para parar e fechar o socket em seguida ao sair do looping.
                if (Thread.currentThread().isInterrupted()) {
                    break;
                }
            }
            serverSocket.close();

        } catch (IOException e) {
            e.printStackTrace();
        }
    }

    /**
     * Método que trata a conexão com um cliente.
     * Recebe comandos: UPLOAD, LIST, DOWNLOAD
     *
     * Exemplos de dados que `in.readLine()` pode receber:
     *
     * 1️⃣ UPLOAD
     * Cliente envia:
     *      "UPLOAD documento.txt"   // comando + nome do arquivo
     *      "1024"                    // tamanho do arquivo em bytes
     * Depois disso, o conteúdo binário do arquivo é enviado via DataOutputStream.
     *
     * 2️⃣ LIST
     * Cliente envia:
     *      "LIST"
     * Servidor envia cada arquivo linha a linha e finaliza com "END".
     *
     * 3️⃣ DOWNLOAD
     * Cliente envia:
     *      "DOWNLOAD imagem.jpg"
     * Servidor envia:
     *      "OK" ou "ERRO: Arquivo não encontrado."
     *      "tamanho do arquivo" (se existir)
     * Depois disso, envia os bytes do arquivo via DataOutputStream.
     */
    private static void handleClient(Socket socket) {
        try (
            // Stream de entrada para ler texto enviado pelo cliente
            BufferedReader in = new BufferedReader(new InputStreamReader(socket.getInputStream())); 
            // Stream de saída para enviar texto ao cliente
            PrintWriter out = new PrintWriter(socket.getOutputStream(), true); 
            // Stream de entrada para ler dados binários (conteúdo de arquivos)
            DataInputStream dataIn = new DataInputStream(socket.getInputStream()); 
            // Stream de saída para enviar dados binários (conteúdo de arquivos)
            DataOutputStream dataOut = new DataOutputStream(socket.getOutputStream()); 
        ) {
            String command; // variável que armazena o comando recebido do cliente

            // Loop para processar comandos enquanto o cliente estiver conectado
            while ((command = in.readLine()) != null) {
                String[] parts = command.split(" "); // separa comando e parâmetros

                // --------------------------------------
                // UPLOAD: Receber arquivo do cliente e organizar por extensão
                // --------------------------------------
                // parts[0] nesse caso irá receber o argumento UPLOAD
                if (parts[0].equalsIgnoreCase("UPLOAD")) {
                    // E parts[1] o arquivo com sua extensão
                    String fileName = parts[1]; // nome do arquivo enviado
                    String extension = "";      // variável para armazenar extensão

                    // Extrai extensão do arquivo (para redirecionar para a pasta do seu arquivo, exemplo /assets/pdf/arquivo.pdf)
                    int dotIndex = fileName.lastIndexOf('.');
                    if (dotIndex > 0 && dotIndex < fileName.length() - 1)
                        extension = fileName.substring(dotIndex + 1).toLowerCase();
                    else
                        extension = "outros"; // caso não tenha extensão

                    // Cria pasta por extensão, se não existir
                    File dirByExt = new File(SERVER_DIR, extension);
                    if (!dirByExt.exists()) dirByExt.mkdirs();

                    // Cria objeto File final dentro da pasta de extensão
                    File file = new File(dirByExt, fileName);

                    // Recebe tamanho do arquivo enviado pelo cliente
                    long fileSize = Long.parseLong(in.readLine());

                    // Recebe conteúdo binário do arquivo e grava no servidor
                    try (FileOutputStream fos = new FileOutputStream(file)) {
                        byte[] buffer = new byte[4096]; // buffer de leitura
                        long remaining = fileSize;       // quantidade de bytes restantes
                        while (remaining > 0) {
                            int read = dataIn.read(buffer, 0, (int) Math.min(buffer.length, remaining));
                            if (read == -1) break;      // fim da transmissão
                            fos.write(buffer, 0, read); // escreve no arquivo
                            remaining -= read;           // decrementa bytes restantes
                        }
                    }

                    // Confirmação para o cliente
                    out.println("Arquivo " + fileName + " recebido com sucesso na pasta: " + extension);
                }

                // --------------------------------------
                // LIST: Listar arquivos disponíveis no servidor
                // --------------------------------------
                else if (parts[0].equalsIgnoreCase("LIST")) {
                    File baseDir = new File(SERVER_DIR); // diretório base
                    String[] extensions = baseDir.list(); // lista de subpastas (extensões)

                    if (extensions != null && extensions.length > 0) {
                        for (String ext : extensions) {
                            File folder = new File(baseDir, ext); 
                            String[] files = folder.list(); // lista de arquivos da pasta
                            if (files != null) {
                                for (String f : files) {
                                    out.println(ext + "/" + f); // envia "pasta/arquivo"
                                }
                            }
                        }
                    } else {
                        out.println("Nenhum arquivo disponível."); // caso não haja arquivos
                    }
                    out.println("END"); // indica fim da lista
                }

                // --------------------------------------
                // DOWNLOAD: Enviar arquivo solicitado pelo cliente
                // --------------------------------------
                else if (parts[0].equalsIgnoreCase("DOWNLOAD")) {
                    String fileName = parts[1]; // nome do arquivo a ser baixado

                    // Procura arquivo em todas as subpastas
                    File file = findFileInSubfolders(new File(SERVER_DIR), fileName);

                    if (file != null && file.exists()) {
                        out.println("OK");          // arquivo encontrado
                        out.println(file.length()); // envia tamanho

                        // Envia conteúdo do arquivo
                        try (FileInputStream fis = new FileInputStream(file)) {
                            byte[] buffer = new byte[4096];
                            int read;
                            while ((read = fis.read(buffer)) != -1) {
                                dataOut.write(buffer, 0, read); // envia bytes
                            }
                        }
                    } else {
                        out.println("ERRO: Arquivo não encontrado."); // arquivo não existe
                    }
                }
            }

            // Fecha conexão com o cliente
            socket.close();
        } catch (IOException e) {
            e.printStackTrace();
        }
    }

    /**
     * Procura recursivamente um arquivo pelo nome em todas as subpastas
     */
    private static File findFileInSubfolders(File dir, String fileName) {
        File[] list = dir.listFiles(); // lista arquivos e pastas
        if (list != null) {
            for (File f : list) {
                if (f.isDirectory()) {
                    File result = findFileInSubfolders(f, fileName); // busca recursiva
                    if (result != null) return result;
                } else if (f.getName().equals(fileName)) {
                    return f; // arquivo encontrado
                }
            }
        }
        return null; // arquivo não encontrado
    }

    /**
     * Método que inicia o cliente para enviar e receber arquivos
     */
    private static void runClient() {
        try (
            Socket socket = new Socket(SERVER_ADDRESS, PORT);  // conecta ao servidor
            PrintWriter out = new PrintWriter(socket.getOutputStream(), true); // envia texto
            BufferedReader in = new BufferedReader(new InputStreamReader(socket.getInputStream())); // recebe texto
            DataOutputStream dataOut = new DataOutputStream(socket.getOutputStream()); // envia dados binários
            DataInputStream dataIn = new DataInputStream(socket.getInputStream());    // recebe dados binários
            Scanner scanner = new Scanner(System.in); // leitura do usuário
        ) {
            System.out.println("Conectado ao servidor.");

            while (true) {
                // Menu do cliente
                System.out.println("\nEscolha uma opção:");
                System.out.println("1 - Upload de arquivo");
                System.out.println("2 - Listar arquivos no servidor");
                System.out.println("3 - Download de arquivo");
                System.out.println("4 - Sair");
                String option = scanner.nextLine();

                // --------------------------------------
                // UPLOAD
                // --------------------------------------
                if (option.equals("1")) {
                    System.out.print("Digite o caminho do arquivo para upload: ");
                    String filePath = scanner.nextLine();
                    File file = new File(filePath); // arquivo local
                    if (!file.exists()) {
                        System.out.println("Arquivo não encontrado.");
                        continue;
                    }

                    out.println("UPLOAD " + file.getName()); // envia comando + nome
                    out.println(file.length());             // envia tamanho

                    // envia conteúdo do arquivo
                    try (FileInputStream fis = new FileInputStream(file)) {
                        byte[] buffer = new byte[4096];
                        int read;
                        while ((read = fis.read(buffer)) != -1) {
                            dataOut.write(buffer, 0, read);
                        }
                    }

                    System.out.println(">> " + in.readLine()); // confirmação
                } 
                // --------------------------------------
                // LIST
                // --------------------------------------
                else if (option.equals("2")) {
                    out.println("LIST"); // solicita lista
                    String response;
                    while (!(response = in.readLine()).equals("END")) {
                        // Verifica se o que vem do app é download, se sim ele evita de listar para o cliente.
                        if(response.split("/")[0].equalsIgnoreCase(PATH_DOWNLOADS.split("/")[1])) continue;
                        System.out.println(response.split("/")[1]); // imprime cada arquivo
                    }
                } 
                // --------------------------------------
                // DOWNLOAD
                // --------------------------------------
                else if (option.equals("3")) {
                    File dirDownloads = new File(PATH_DOWNLOADS); 
                    if (!dirDownloads.exists()) dirDownloads.mkdirs();
                    
                    System.out.print("Digite o nome do arquivo para download: ");
                    String fileName = scanner.nextLine();
                    out.println("DOWNLOAD " + fileName); // envia comando

                    String serverResponse = in.readLine();
                    if (serverResponse.equals("OK")) {
                        long fileSize = Long.parseLong(in.readLine()); // lê tamanho
                        File file = new File("assets/downloads/download_" + fileName); // arquivo local

                        // recebe conteúdo do arquivo
                        try (FileOutputStream fos = new FileOutputStream(file)) {
                            byte[] buffer = new byte[4096];
                            long remaining = fileSize;
                            while (remaining > 0) {
                                int read = dataIn.read(buffer, 0, (int) Math.min(buffer.length, remaining));
                                if (read == -1) break;
                                fos.write(buffer, 0, read);
                                remaining -= read;
                            }
                        }

                        System.out.println("Arquivo baixado como " + file.getName());
                    } else {
                        System.out.println(serverResponse); // erro ou mensagem
                    }
                } 
                // --------------------------------------
                // SAIR
                // --------------------------------------
                else if (option.equals("4")) {
                    System.out.println("Saindo...");
                    break;
                } else {
                    System.out.println("Opção inválida.");
                }
            }

        } catch (IOException e) {
            e.printStackTrace();
        }
    }
}
