# Parallel News Aggregator

A high-performance, multi-threaded Java application designed to process, filter, and categorize large volumes of news articles in JSON format. The project implements the **Replicated Workers** paradigm to achieve efficient data parallelism.

## 🚀 Key Features
* **Duplicate Detection:** Filters duplicate articles based on UUID or Title across thousands of files.
* **Categorization & Localization:** Groups articles by predefined categories and languages.
* **Keyword Frequency Analysis:** Extracts, sanitizes, and counts word occurrences in English articles, filtering out common linking words.
* **Statistical Reporting:** Generates aggregated statistics (e.g., top authors, most recent articles, top categories).

## 🛠️ Technical Architecture & Synchronization
The workload is statically divided among a fixed set of threads to minimize communication overhead. The execution is synchronized in phases:

1. **Read & Count:** Threads use **Jackson annotations** (`@JsonProperty`) to parse JSON files into POJOs and count ID/Title occurrences.
2. **Global Synchronization:** A `CyclicBarrier` ensures all threads finish reading before moving to validation.
3. **Filter & Process:** Threads iterate through their local collections and validate unique articles, processing text via regex splitting.
4. **Thread-Safe Aggregation:** The program heavily relies on `ConcurrentHashMap` using the atomic `merge()` operation, alongside `Collections.synchronizedList`, to safely aggregate local results into global maps.

## 📊 Performance & Scalability Analysis
The application was stress-tested on a dataset of **13,789 articles** using an Intel Core i9-13900HX processor. Performance scales efficiently, proving the effectiveness of the parallelization strategy.

| Threads | Avg. Execution Time (s) | Speedup S(p) | Efficiency E(p) |
|---------|-------------------------|--------------|-----------------|
| 1       | 55.743                  | 1.00         | 100%            |
| 2       | 25.858                  | 2.15         | 107.5%          |
| 4       | 20.731                  | 2.68         | 67.0%           |

*Note: Efficiency drops at 4 threads due to hitting the disk I/O bottleneck when reading thousands of small JSON files concurrently.*

## ⚙️ How to Build and Run
This project includes a `Makefile` for easy compilation.

**Clone the repository:**
   ```
  git clone https://github.com/RaresOprea04/parallel-news-aggregator.git
   ```
**1.Navigate to the project directory:**
   ```
  cd parallel-news-aggregator/src
   ```

**2.Build the project:**
   ```
  make build
   ```
**3.Run the application:**
   ```
    make run ARGS="<num_threads> <articles_list.txt> <config_file.txt>"
```

### ❗Otherwise, you can test an automated checker ❗

*1.**Go to the automated checker directory:**
   ```
  cd parallel-news-aggregator/checker
   ```
*2.**Run the checker with all provided test cases:**
   ```
  ./checker.sh
   ```