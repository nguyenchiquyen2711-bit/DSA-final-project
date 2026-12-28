# PUMA Shop: Full-Text Search & Live Autocomplete

**DSA Project, Topic A01**

A PUMA-style online shop built around a hand-written full-text search engine. It has two parts:

- **Search core:** an incremental inverted index over title, description and body, with live prefix search, ranking, highlighting and typo suggestions.
- **Shop layer:** catalogue, filters, store locator, cart, orders, accounts and reviews.

It runs on plain **JDK 17+** with no external Java libraries. The web interface is in Vietnamese.

> This is a student project for educational use. It is not affiliated with or endorsed by PUMA.

## Quick start

**Windows:** double-click `run.bat`, or run `run.bat 8090` to use another port. It rebuilds the project, runs both test suites, starts the server and opens the browser.

**Manual build (Windows cmd).** Run all commands from the project root, because the server reads `web/` and `data/` through relative paths.

```bat
rmdir /s /q out
dir /s /b src\*.java > sources.txt
javac -encoding UTF-8 -d out @sources.txt
java -cp out puma.SelfTest
java -cp out puma.ShopTest
java -cp out puma.Main 8080
```

`javac @sources.txt` fails if the project path contains spaces. Use `run.bat` or a path such as `C:\dsa\DSA-final-project`.

**Linux / macOS**

```bash
javac -encoding UTF-8 -d out $(find src -name "*.java")
java -cp out puma.Main 8080
```

**IntelliJ IDEA:** open the folder as a Maven project, set the main class to `puma.Main` and the working directory to the project root.

| Page | URL |
|---|---|
| Shop | http://localhost:8080/ |
| DSA Lab | http://localhost:8080/lab |

The first line printed by the server should be `shop: N fixed products`, where `N` is the number of products in the catalogue file. Press `Ctrl + C` to stop.

### Admin account

The username is `admin`. The password comes from `--admin-password` or the `PUMA_ADMIN_PASSWORD` environment variable. If neither is set, a random password is generated and printed in the server window.

Only the admin can process the order queue and add, edit, delete or import search documents.

### Server options

| Option | Meaning |
|---|---|
| `<port>` | HTTP port (default `8080`) |
| `--products <file>` | Use another product catalogue |
| `--docs <file.jsonl\|csv>` | Load extra documents into the search engine |
| `--admin-password <pw>` | Set the admin password |

## Features

### Search

- Searches title, description and body. Completed words are combined with **AND**, and the word being typed is matched as a **prefix**.
- Ranked results with matched fields, highlighted terms and context snippets.
- **Accent-insensitive:** `giay` and `giày` return the same results. Highlighting still uses the original text.
- **"Did you mean":** when a query has no results, the Trie is searched by edit distance, including swapped neighbouring letters. The limit is 0 for words of 1-2 characters, 1 for 3-5 and 2 for longer words.
- **Autocomplete:** suggests the terms that appear in the most documents.
- **Incremental updates:** add, update and delete take effect immediately, without rebuilding the index.

### Shop

- Product grid with filters (category, gender, sport, price, sale, new arrivals), sorting, paging and related products.
- Store locator sorted by distance, store text search and stock per size.
- Cart with Undo, a maximum of 10 units per line, and promo codes `PUMA10` (10% off), `FREESHIP` and `WELCOME100` (100,000 VND off orders from 1,000,000 VND).
- Home delivery or Click & Collect. Delivery costs 30,000 VND and is free from 1,500,000 VND.
- Order history, cancellation before confirmation, and a first-in, first-out processing queue.
- Guest checkout, optional accounts, wishlist, recently viewed products and reviews.
- Payment methods are recorded only. **No real money is processed.**

### DSA Lab

| Tab | Purpose |
|---|---|
| Tổng quan (Overview) | Index and catalogue statistics, charts, automatic checks |
| Benchmark | Sample queries, suggestions and shop scenarios, compared with a sequential scan |
| Quy mô (Scale) | Builds a separate synthetic index of up to 300,000 documents and measures it |
| Truy vấn (Query) | Live search with an explanation of how the index handles the query |
| Tài liệu (Documents) | Import, add, edit and delete documents (admin only) |

The shop and the Lab share one search index. Editing or deleting a product document in the Lab therefore changes what shop search returns.

## Data structures

| Structure | Used for | Cost | Source |
|---|---|---|---|
| Trie (sorted children, binary search) | Term dictionary, prefix expansion, typo search | O(L log σ) lookup | `index/Trie` |
| Posting list (sorted dynamic array) | Documents containing each term | O(log n) find, O(n) worst-case insert or delete | `index/PostingList` |
| Hash map (separate chaining) | ID and SKU lookup, stock, sessions | O(1) average | `ds/StringIntMap`, `ds/StringMap` |
| Bounded min-heap | Top-k results and suggestions | O(log k) per candidate | `ds/TopK` |
| AVL tree | Price range filter, related products | O(log n + m) range query | `ds/Avl` |
| Merge sort (stable) | Price, rating, newest and distance ordering | O(n log n) | `ds/Sort` |
| Linked list | Cart lines | O(n) | `shop/Cart` |
| Stack (bounded to 50) | Cart Undo | O(1) push and pop | `ds/Stack` |
| Circular queue | Pending orders | O(1) amortised | `ds/Queue` |

*L = word length, σ = branching factor, n = stored items, m = matches, k = results kept.*

Some supporting code (accounts, reviews, order history, file loading) uses standard JDK collections. The brute-force oracle uses them on purpose, so that it shares no index code with the engine.

## Search design rules

| Rule | Definition | Why |
|---|---|---|
| Token | A run of Unicode letters and digits, lower-cased with diacritics removed (`đ` becomes `d`). `RS-X` becomes `rs`, `x` | Predictable splitting, and Vietnamese can be typed without accents |
| Query | If the text ends in a letter or digit, the last word is a prefix. Otherwise every word is complete | Matches how people type: a space means the word is finished |
| Matching | All completed words must be present, possibly in different fields. Empty or punctuation-only queries return nothing | AND narrows results as the user types |
| Score | Sum of `field weight × term frequency`: title 5, description 3, body 1. Frequency is capped at 255 per term and field | A title match says more than a body match. The cap lets all three counts fit in one `int` |
| Ties | The smaller document ID (string order) comes first | Results are reproducible |

For shop products, the indexed *title* is the product name, the *description* is category, gender and sport, and the *body* is the product description plus category, gender, sport and colours.

**Query flow:** parse the query, expand the prefix in the Trie, walk the shortest posting list, binary-search the others, then keep the best `k` in the heap.

## Testing and benchmarking

| Suite | Checks | Covers |
|---|---|---|
| `puma.SelfTest` | 37 | Field matching, AND and prefix, ties, updates, accents, typos, and 1,200 random queries compared with the oracle (before and after 600 random changes) |
| `puma.ShopTest` | 75 | The shop layer |

To benchmark at scale:

```bash
java -Xmx4g -cp out puma.Bench 10000 100000
```

It prints a Markdown table with build time, index size, p50/p95/p99 latency over 10 mixed queries, speed-up over a sequential scan, add/update/delete cost and an oracle check. One million documents is optional and needs more memory (for example `-Xmx8g`). Timings depend on the machine, so report the CPU and RAM with them.

## Product data

The catalogue is `data/puma_products.jsonl` (tracked by Git). It contains **1,162 products**:

| Group | Count | Notes |
|---|---|---|
| Products referenced from vn.puma.com | 162 | Each has its own image URL. 100 of them have **estimated demo prices** (`priceIsEstimate: true`), not verified list prices |
| Generated samples (`SKU` starts with `SMP`) | 1,000 | Not PUMA data. No photos, so the UI draws an SVG placeholder |

Stores and stock levels are also sample data.

### Format

One JSON object per line. A single `{"items": [...]}` object or a JSON array is also accepted.

```json
{"sku":"ABC_01","name":"Giày thể thao ABC","category":"Shoes","gender":"Men","sport":"Running","price":2500000,"isNew":true}
```

- `sku` is required and must be unique. `category` is `Shoes`, `Clothing` or `Accessories`.
- Optional fields: `description`, `colors`, `sizes`, `sale` (discounted price, 0 = none), `rating`, `reviews`, `releaseRank` (higher = newer), `image`, `url`.
- Missing `gender` becomes `Unisex`. Missing `sizes` get the default range for the category.
- If the file already uses `releaseRank`, a line without it counts as the newest. You can add a product by appending one line.

Restart the server after editing the file. If the file does not exist, 1,500 sample products are generated once and saved.

### Sample data tool

```bash
java -cp out puma.data.SampleProducts          # reset to 1,000 samples
java -cp out puma.data.SampleProducts 5000     # 5,000 samples
java -cp out puma.data.SampleProducts 0        # remove all samples
```

Each run replaces the old samples and keeps the other products. It also rewrites the file with the standard fields only, so **`priceIsEstimate` and `source` are dropped**. Keep a copy if you need them.

To generate documents for load testing only:

```bash
java -cp out puma.data.DataGenerator 100000 data/search_documents.jsonl
```

### Product images

Product photos are not bundled. The UI loads them from PUMA's image URLs, which needs an Internet connection. To save the 162 photos locally (Python 3):

```bash
py download_product_images.py        # Linux/macOS: python3 download_product_images.py
```

Results are written to `IMAGE_DOWNLOAD_REPORT.txt`, and running it again retries failed downloads. The script needs `data/PUMA_ADDITIONAL_100_IMAGE_SOURCES.jsonl`.

To use your own images, see `web/images/README.txt` for file naming.

`tools/FillImages.java` is an optional tool that lends image links to products without one. It writes a new file and leaves the original unchanged:

```bash
java tools/FillImages.java data/puma_products.jsonl data/puma_products_filled.jsonl
```

Borrowed images are illustrations only and should be labelled as such.

## Project structure

```
src/main/java/puma/
  ds/        hand-written data structures
  text/      tokenizer
  index/     Trie, posting lists, inverted index, document store
  search/    query parser, search engine, snippets, brute-force oracle
  model/     document and field definitions
  data/      loaders and data generators
  shop/      catalogue, stores, cart, orders, accounts, reviews
  web/       HTTP server and REST APIs
  Main, SelfTest, ShopTest, Bench
web/         shop.html (shop), index.html (DSA Lab), images, fonts
data/        product catalogue and image source list
tools/       FillImages.java
```

## Main API endpoints

| Endpoint | Purpose |
|---|---|
| `GET /api/search?q=&k=` | Full-text search |
| `GET /api/compare?q=&k=` | Index result against the brute-force oracle |
| `GET /api/stats` | Index statistics |
| `/api/doc`, `/api/import` | Document management (changes need admin) |
| `/api/lab/{overview,bench,explain,scale}` | DSA Lab measurements (they do not change shop data) |
| `/api/shop/*` | Products, stores, cart, checkout, orders, accounts, reviews |

Signed-in requests send the session token in the `X-Token` header.

## Data storage and security

- Passwords are stored as salted PBKDF2-HMAC-SHA256 hashes. Five wrong attempts lock that email for one minute.
- Carts, wishlists, orders, accounts and reviews are saved to `data/state/shop-state.txt`. Stock and the order queue are rebuilt from the orders at startup.
- Login sessions are kept in memory, so users must sign in again after a restart.
- `data/state/` contains personal data. It is in `.gitignore` and must not be published.
- The server uses plain HTTP and listens on all network interfaces. Use it for local demos only.

## Topic A01 requirements

| Requirement | Status |
|---|---|
| Index title, description and body, including empty fields | Done |
| `search(query, k)`: AND, prefix on the last word, character and tie rules | Done |
| Reproducible relevance, matched fields, snippets | Done |
| Load, add, update, delete and search-as-you-type, visible in the GUI | Done |
| GUI with import, search box, edit/delete, highlighting, speed and index size | Done |
| Tests for title, description and body matches, AND, prefix, ties, empty input, update, delete | Done (`SelfTest`) |
| Measurements at 10k and 100k (1M optional) | Tool ready (`Bench`, Scale tab). Posting visits are shown only for the live index, and latency is not measured keystroke by keystroke |
| Oracle comparison at 10k and 100k | Done by `Bench` on a small query set (10 queries, plus 4 after updates) |

## Known limitations

- Very short prefixes are the slowest queries, because the postings of every matching term are merged.
- One search engine instance handles one query at a time (synchronized methods).
- Deleting documents does not reclaim their internal slots or unused Trie nodes.
- No real payment or HTTPS.

## Credits

- **Font:** Barlow Condensed, SIL Open Font License 1.1 (`web/fonts/`). Inter is loaded from Google Fonts, with a system fallback.
- **Product names, images and links:** property of PUMA, used for study only.
- **Banner (`web/images/hero.jpg`):** taken from Pinterest, license unverified. Replace it before publishing the project.
