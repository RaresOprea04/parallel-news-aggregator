import java.io.*;
import java.util.*;
import java.util.concurrent.*;
import java.util.logging.Logger;

import com.fasterxml.jackson.databind.ObjectMapper;

public class Tema1 {
    public static final ObjectMapper objectMapper = new ObjectMapper(); // Obiect Jackson partajat

    // Resurse partajate intre thread uri
    protected static Set<String> targetLanguages;
    protected static Set<String> targetCategories;
    protected static Set<String> linkingWords;

    // Structuri Thread-Safe
    protected static ConcurrentHashMap<String, Integer> idCounts = new ConcurrentHashMap<>();
    protected static ConcurrentHashMap<String, Integer> titleCounts = new ConcurrentHashMap<>();
    protected static List<Article> validArticles = Collections.synchronizedList(new ArrayList<>());
    protected static ConcurrentHashMap<String, Integer> keywordCounts = new ConcurrentHashMap<>();

    public static void main(String[] args) throws IOException, InterruptedException {
        if (args.length < 3) { // format rulare
            Logger logger = Logger.getLogger(Tema1.class.getName());
            logger.severe("Usage: java Tema1 <threads> <articles_file> <inputs_file>");
            return;
        }

        int numThreads = Integer.parseInt(args[0]);
        String articlesFilePath = args[1]; // fisier cu articole
        String inputsFilePath = args[2]; // fisier cu configurari

        // 1. Citire configurari
        List<String> auxFiles = readLinesAndResolve(inputsFilePath);
        targetLanguages = new HashSet<>(readSimpleLines(auxFiles.get(0)));
        targetCategories = new HashSet<>(readSimpleLines(auxFiles.get(1)));
        List<String> rawLinking = readSimpleLines(auxFiles.get(2)); // citire linking words
        linkingWords = new HashSet<>();
        for (String w : rawLinking) { // parsez linking words
            linkingWords.add(w.toLowerCase()); // le punem pe toate cu litere mici
        }

        // 2. Citire si rezolvare cai articole
        List<String> jsonPaths = readLinesAndResolve(articlesFilePath);

        // 3. Creare si pornire thread uri
        CyclicBarrier barrier = new CyclicBarrier(numThreads);
        NewsWorker[] workers = new NewsWorker[numThreads];

        int chunkSize = jsonPaths.size() / numThreads;
        int remainder = jsonPaths.size() % numThreads;
        int start = 0;

        for (int i = 0; i < numThreads; i++) {
            int end = start + chunkSize + (i < remainder ? 1 : 0);

            // Creez si pornesc thread ul
            workers[i] = new NewsWorker(start, end, jsonPaths, barrier);
            workers[i].start();
            start = end;
        }

        // 4. Asteptare thread uri
        for (int i = 0; i < numThreads; i++) {
            workers[i].join();
        }

        // 5. Generare fisiere output
        generateOutputFiles();
    }

    private static void generateOutputFiles() throws IOException {
        // 1. Sortare articole valide
        validArticles.sort((a1, a2) -> {
            int dateC = a2.getPublished().compareTo(a1.getPublished()); // comparam datele
            if (dateC != 0) return dateC; // daca nu sunt egale, sortez dupa data descrescator
            return a1.getUuid().compareTo(a2.getUuid()); // daca sunt egale, sortez dupa uuid
        });

        // 2. Generez fisierul all_articles.txt cu toate articolele valide
        PrintWriter pwAll = new PrintWriter("all_articles.txt");
        for (Article a : validArticles) {
            pwAll.println(a.getUuid() + " " + a.getPublished());
        }
        pwAll.close(); // inchid fisierul

        // 3. Pregatire date categorii
        Map<String, List<String>> catToUuid = new HashMap<>(); // mapa categorie -> lista uuid

        for (Article a : validArticles) {
            if (a.getCategories() != null) { // daca are categorii
                for (String cat : new HashSet<>(a.getCategories())) { // folosesc set ca sa evit duplicate interne
                    if (targetCategories.contains(cat)) {
                        List<String> list = catToUuid.get(cat); // iau lista curenta
                        if (list == null) {
                            list = new ArrayList<>(); // daca nu exista, creez una noua
                            catToUuid.put(cat, list);
                        }
                        list.add(a.getUuid()); // adaug uuid ul articolului
                    }
                }
            }
        }
        writeGroupFiles(catToUuid); // scriu fisierele de categorii

        // 4. Pregatire date limbi
        Map<String, List<String>> lngToUuid = new HashMap<>();

        for (Article a : validArticles) { // parcurg articolele valide
            if (targetLanguages.contains(a.getLanguage())) { // daca e in lista de limbi data
                String lang = a.getLanguage(); // iau limba articolului
                List<String> list = lngToUuid.get(lang); // iau lista curenta
                if (list == null) {
                    list = new ArrayList<>(); // daca nu exista, creez una noua
                    lngToUuid.put(lang, list);
                }
                list.add(a.getUuid()); // adaug uuid ul articolului
            }
        }
        writeGroupFiles(lngToUuid); // scriu fisierele de limbi

        // 5. KeyWords count
        List<Map.Entry<String, Integer>> sortedKeywords = new ArrayList<>(keywordCounts.entrySet());
        sortedKeywords.sort((e1, e2) -> {
            int date1 = e2.getValue().compareTo(e1.getValue()); // comparam nr de aparitii
            if (date1 != 0) return date1; // daca nu sunt egale, sortam dupa cel mai mare descr
            return e1.getKey().compareTo(e2.getKey()); // daca sunt egale, le compar lexicografic
        });

        PrintWriter pwKeywords = new PrintWriter("keywords_count.txt");
        for (Map.Entry<String, Integer> entry : sortedKeywords) { // scriu in fisier toate cuvintele
            pwKeywords.println(entry.getKey() + " " + entry.getValue());
        }
        pwKeywords.close();

        // 6. Reports
        Map<String, Integer> authorsCount = new HashMap<>(); // autor -> nr articole
        Map<String, Integer> languageCount = new HashMap<>(); // limba -> nr articole
        Map<String, Integer> categoriesCount = new HashMap<>(); // categorie -> nr articole
        for (Article art : validArticles) { // parcurg articolele valide
            String author = art.getAuthor();
            String language = art.getLanguage();

            if (authorsCount.containsKey(author)) { // daca exista, incrementez
                authorsCount.put(author, authorsCount.get(author) + 1);
            } else {
                authorsCount.put(author, 1); // daca nu, il adaug
            }

            if (languageCount.containsKey(language)) { // daca exista, incrementez
                languageCount.put(language, languageCount.get(language) + 1);
            } else {
                languageCount.put(language, 1); // daca nu, il adaug
            }

            if (art.getCategories() != null) { // daca are categorii
                // Creez un Set din lista de categorii ca sa elimin duplicatele
                Set<String> distinctCats = new HashSet<>(art.getCategories());

                // 2. Iterez prin set ul de categorii distincte
                for (String cat : distinctCats) {
                    if (categoriesCount.containsKey(cat)) { // daca exista, incrementez
                        categoriesCount.put(cat, categoriesCount.get(cat) + 1);
                    } else { // daca nu, il adaug
                        categoriesCount.put(cat, 1);
                    }
                }
            }
        }

        // Creez fisierul de report
        PrintWriter reportWriter = new PrintWriter("reports.txt");

        // 1. Duplicatele - calculare
        long totalProcessedArticles = 0;
        for (Integer i : idCounts.values()) {
            totalProcessedArticles += i;
        }
        long duplicates = totalProcessedArticles - validArticles.size();
        reportWriter.println("duplicates_found - " + duplicates);

        // 2. Unique articles - calculare
        reportWriter.println("unique_articles - " + validArticles.size());

        // 3. Best author
        List<Map.Entry<String, Integer>> sortedAuthors = new ArrayList<>(authorsCount.entrySet());
        sortedAuthors.sort((e1, e2) -> { // sortare desc dupa nr articole, apoi alfabetic
            int value = e2.getValue().compareTo(e1.getValue()); // comparam nr de articole
            if (value != 0) return value; // daca nu sunt egale, sortam dupa cel mai mare descr
            return e1.getKey().compareTo(e2.getKey()); // daca sunt egale, le compar lexicografic
        });
        if (!sortedAuthors.isEmpty()) {
            reportWriter.println("best_author - " + sortedAuthors.get(0).getKey() + " " + sortedAuthors.get(0).getValue());
        }

        // 4. Top language
        List<Map.Entry<String, Integer>> sortedLanguages = new ArrayList<>(languageCount.entrySet());
        sortedLanguages.sort((e1, e2) -> { // sortare desc dupa nr articole, apoi alfabetic
            int value = e2.getValue().compareTo(e1.getValue());
            if (value != 0) return value;
            return e1.getKey().compareTo(e2.getKey());
        });
        if (!sortedLanguages.isEmpty()) {
            reportWriter.println("top_language - " + sortedLanguages.get(0).getKey() + " " + sortedLanguages.get(0).getValue());
        }

        // 5. Top Cathegory
        List<Map.Entry<String, Integer>> sortedCategories = new ArrayList<>(categoriesCount.entrySet());
        sortedCategories.sort((e1, e2) -> { // sortare desc dupa nr articole, apoi alfabetic
            int value = e2.getValue().compareTo(e1.getValue());
            if (value != 0) return value;
            return e1.getKey().compareTo(e2.getKey());
        });
        if (!sortedCategories.isEmpty()) { // daca exista categorii
            String bestCategory = sortedCategories.get(0).getKey(); // iau categoria cu cele mai multe articole
            String formatedCategory = bestCategory.replace(" ", "_").replace(",", "");
            reportWriter.println("top_category - " + formatedCategory + " " + sortedCategories.get(0).getValue());
        }

        // 6. Most Recent Article
        if (!validArticles.isEmpty()) {
            reportWriter.println("most_recent_article - " + validArticles.get(0).getPublished() + " " + validArticles.get(0).getUrl());
        }

        // 7. Top KeyWord
        if (!sortedKeywords.isEmpty()) {
            reportWriter.println("top_keyword_en - " + sortedKeywords.get(0).getKey() + " " + sortedKeywords.get(0).getValue());
        }

        reportWriter.close();

    }


    private static void writeGroupFiles(Map<String, List<String>> inputMap) throws IOException {
        //  Iau fiecare nume din map
        for (Map.Entry<String, List<String>> entry : inputMap.entrySet()) {
            String keyName = entry.getKey();

            // Extrag lista de ID-uri aasociata acestui nume
            List<String> uuidList = inputMap.get(keyName);

            // Sortez alfabetic lista de ID-uri
            Collections.sort(uuidList);

            // Formatez numele fisierului
            String fileName = keyName;
            fileName = fileName.replace(" ", "_"); // inlocuiesc spatiile cu _
            fileName = fileName.replace(",", "");  // elimin virgulele
            fileName = fileName + ".txt";          // adaug extensia .txt

            // Deschid fisierul pentru scriere
            PrintWriter writer = new PrintWriter(fileName);

            for (String uuid : uuidList) { // scriu fiecare uuid in fisier
                writer.println(uuid);
            }

            writer.close();
        }
    }

    private static List<String> readLinesAndResolve(String filePath) throws IOException {
        List<String> resolvedPaths = new ArrayList<>();

        // Creez obiectul fisier
        File inputFile = new File(filePath);

        // Iau calea folderului parinte
        String parentFolder = inputFile.getParent();

        // Daca e null, inseamna ca e in folderul curent
        if (parentFolder == null) {
            parentFolder = "."; // pun folderul curent
        }

        Scanner scanner = new Scanner(inputFile); // folosesc Scanner pentru citire usoara
        if (scanner.hasNextLine()) { // sar peste prima linie cu nr de elemente
            scanner.nextLine();
        }

        // Citire linie cu linie
        while (scanner.hasNextLine()) {
            String line = scanner.nextLine().trim(); // tai spatiile de la inceput si sfarsit

            if (!line.isEmpty()) {
                // creez obiectul fisiere cu ajutorul caii parinte si a liniei citite
                File actualFile = new File(parentFolder, line);

                // folosesc canonical path ca sa rezolv orice ./ sau ../ din cale
                resolvedPaths.add(actualFile.getCanonicalPath());
            }
        }

        scanner.close();
        return resolvedPaths;
    }


    private static List<String> readSimpleLines(String filePath) throws FileNotFoundException {
        List<String> result = new ArrayList<>(); // lista rezultata
        File inputFile = new File(filePath); // creez obiectul fisier cu calea data

        Scanner scanner = new Scanner(inputFile); // folosesc Scanner pentru citire usoara

        if (scanner.hasNextLine()) { // sar peste prima linie cu nr de elemente
            scanner.nextLine();
        }

        while (scanner.hasNextLine()) { // citire linie cu linie
            String line = scanner.nextLine().trim(); //  tai spatiile de la inceput si sfarsit

            if (!line.isEmpty()) {
                result.add(line); // adaug linia in lista rezultata
            }
        }

        scanner.close();
        return result;
    }
}