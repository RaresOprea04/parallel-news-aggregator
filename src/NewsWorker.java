import com.fasterxml.jackson.core.type.TypeReference;

import java.io.File;
import java.util.*;
import java.util.concurrent.BrokenBarrierException;
import java.util.concurrent.CyclicBarrier;

public class NewsWorker extends Thread {
    private final int start;
    private final int end;
    private final List<String> jsonPaths;
    private final CyclicBarrier barrier;
    private final List<Article> localArticles = new ArrayList<>(); // tin minte articolele ca sa nu le recitesc in urm etape
    private final Map<String, Integer> localKeyWordsCount = new HashMap<>(); // tin minte cuvintele cheie locale

    public NewsWorker(int start, int end, List<String> jsonPaths, CyclicBarrier barrier) {
        this.start = start;
        this.end = end;
        this.jsonPaths = jsonPaths;
        this.barrier = barrier;
    }

    @Override
    public void run() {
        // Pasul 1: Citire + contorizare ID uri si Titluri
        for (int i = start; i < end; i++) {
            File f = new File(jsonPaths.get(i));
            if (!f.exists()) continue; // daca nu exista file ul
            try { // citesc fisierul
                List<Article> fileArticles = Tema1.objectMapper.readValue(f, new TypeReference<List<Article>>() {
                });
                if (fileArticles != null) { // daca am articole in fisier
                    for (Article art : fileArticles) {
                        if (art == null) continue; // si articolul nu e null

                        localArticles.add(art);

                        // Folosesc valorile sau string gol daca e null
                        String uuid = art.getUuid() != null ? art.getUuid() : "";
                        String title = art.getTitle() != null ? art.getTitle() : "";

                        Tema1.idCounts.merge(uuid, 1, Integer::sum);
                        Tema1.titleCounts.merge(title, 1, Integer::sum);
                    }
                }
            } catch (Exception e) { // dau catch la exceptii ca sa nu crape thread ul
            }
        }

        //  Sincronizare
        try {
            barrier.await();
        } catch (InterruptedException | BrokenBarrierException e) {
            return;
        }

        //  Pasul 2: Filtrare + Procesare Cuvinte Cheie
        for (Article art : localArticles) {
            try { //
                String uuid = art.getUuid() != null ? art.getUuid() : "";
                String title = art.getTitle() != null ? art.getTitle() : "";

                int idCount = Tema1.idCounts.getOrDefault(uuid, 0);
                int titleCount = Tema1.titleCounts.getOrDefault(title, 0);

                if (idCount == 1 && titleCount == 1) {
                    Tema1.validArticles.add(art);

                    if ("english".equals(art.getLanguage())) {
                        processKeyWords(art);
                    }
                }
            } catch (Exception e) { // prind exceptii ca sa nu crape thread ul
            }
        }

        //  Pasul 3: Actualizare contorizare Cuvinte Cheie globale
        for (Map.Entry<String, Integer> entry : localKeyWordsCount.entrySet()) {
            String word = entry.getKey(); // iau cuvantul
            int countToAdd = entry.getValue(); // iau nr de aparitii in articole diferite ale cuvantului

            Tema1.keywordCounts.merge(word, countToAdd, Integer::sum);
        }
    }

    private void processKeyWords(Article art) {
        if (art.getText() == null) return; // daca nu e text, ies
        Set<String> wordsFoundInArticle = new HashSet<>();

        String text = art.getText();
        // folosesc split cu regex ca sa iau cuvintele
        String[] tokens = text.split("\\s+"); // impart dupa spatii albe
        // Elimin din fiecare cuv orice caracter ce nu e litera si il trec la lowercase
        for (String token : tokens) {
            String filteredWord = token.toLowerCase().replaceAll("[^a-z]", "");
            // daca nu e gol si nu e linking word, il adaug
            if (!filteredWord.isEmpty() && !Tema1.linkingWords.contains(filteredWord)) {
                wordsFoundInArticle.add(filteredWord);
            }
        }
        // Contorizez cuvintele gasite in articol
        for (String word : wordsFoundInArticle) {
            if (localKeyWordsCount.containsKey(word)) {
                localKeyWordsCount.put(word, localKeyWordsCount.get(word) + 1);
            } else {
                localKeyWordsCount.put(word, 1);
            }
        }
    }
}