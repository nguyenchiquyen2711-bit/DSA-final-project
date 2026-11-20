# DSA Project – Puma Shop · Topic A01: Full-Text Search & Live Autocomplete

Phase 1 (khung sườn): lõi tìm kiếm tự cài đặt + GUI web + bộ test đối chứng. Không cần thư viện ngoài (chỉ JDK 17+).

## Chạy

Chạy tất cả lệnh từ thư mục gốc của project (server đọc `web/index.html` theo đường dẫn tương đối).

Windows (cmd):
```
dir /s /b src\*.java > sources.txt
javac -encoding UTF-8 -d out @sources.txt
java -cp out puma.SelfTest
java -cp out puma.data.DataGenerator 100000 data\puma_100k.jsonl
java -Xmx2g -cp out puma.Main data\puma_100k.jsonl 8080
```
Linux/macOS: `javac -encoding UTF-8 -d out $(find src -name "*.java")`, các lệnh còn lại giống trên (đổi `\` thành `/`).
Mở http://localhost:8080/ . Không truyền file dữ liệu thì app chạy với 3 tài liệu mẫu. IntelliJ: mở thư mục như Maven project (`pom.xml`), main class `puma.Main`.

## Cấu trúc

| Package | Nội dung | Kiến thức DSA |
|---|---|---|
| `puma.ds` | `IntList` (mảng động), `StringIntMap` (hash map, chaining bằng linked list), `TopK` (binary min-heap giới hạn k) | Dynamic array, linked list, hash table, heap |
| `puma.index` | `Trie` (con sắp xếp + binary search), `PostingList` (mảng id tăng dần), `InvertedIndex`, `DocStore` | Trie, binary search, inverted index |
| `puma.search` | `QueryParser`, `SearchEngine`, `Snippet`, `BruteForceSearcher` (oracle) | Giao posting list, top-k |
| `puma.data` | `JsonLite`, `DataLoader` (JSONL/CSV), `DataGenerator` | Parsing |
| `puma.web` | `Server` (JDK `HttpServer`, REST + GUI) | |
| `web/index.html` | GUI: ô tìm live, highlight, sửa/xóa/thêm, import, bảng tốc độ/RAM, so sánh với oracle | |
| `puma.SelfTest` | 25 kiểm tra, gồm 1200 truy vấn ngẫu nhiên so với oracle (trước và sau 600 lần add/update/delete) | |

## Quy tắc thiết kế (cần nêu trong báo cáo – đề bài yêu cầu "define and justify")

- **Token**: dãy liên tiếp chữ/số Unicode, chuyển chữ thường; mọi ký tự khác (dấu cách, dấu câu, `-`, `_`) là dấu phân cách. Ví dụ `RS-X` → `rs`, `x`.
- **Query**: nếu chuỗi gõ kết thúc bằng chữ/số thì từ cuối là **prefix** (đang gõ); ngược lại mọi từ đều đã hoàn chỉnh. Từ hoàn chỉnh dùng **AND** (có thể nằm ở các field khác nhau). Truy vấn rỗng / chỉ dấu câu → 0 kết quả.
- **Điểm**: `score = Σ_từ Σ_field  trọng_số(field) × tf` với title = 5, description = 3, body = 1; tf mỗi (term, field) bị chặn ở 255. Với từ prefix, cộng điểm của mọi term bắt đầu bằng prefix.
- **Hòa điểm**: id nhỏ hơn (so sánh chuỗi) đứng trước → kết quả lặp lại được.
- **Matched field(s)**: các field chứa ít nhất một từ của query. Snippet lấy từ body nếu body khớp, nếu không thì description; khớp riêng title thì hiện đầu description.
- **Cập nhật tăng dần**: add/update/delete chỉ chạy lại tokenizer cho đúng tài liệu đó và sửa posting list của các term của nó; không rebuild.
- **Oracle**: `BruteForceSearcher` quét toàn bộ tài liệu bằng `HashMap` của JDK, không dùng chung code index; `/api/compare` và `SelfTest` so sánh id, điểm, field mask, thứ tự.

## Đối chiếu yêu cầu A01

| Yêu cầu | Trạng thái |
|---|---|
| Index title + description + body, xử lý field rỗng | Xong |
| `search(query,k)`, AND + prefix từ cuối, quy tắc ký tự/hòa điểm | Xong |
| Relevance rule tái lập được, matched field, snippet | Xong |
| load / add / update / delete / gõ từng ký tự, cập nhật tăng dần và hiện ngay trên GUI | Xong |
| GUI: import, ô tìm, sửa/xóa, highlight, panel tốc độ + kích thước index | Xong (cơ bản) |
| Test title-only / desc-only / body-only / AND / prefix / ties / empty / update / delete | Xong (`SelfTest`) |
| Đo 10k / 100k (tùy chọn 1M): p50/p95 latency theo phím, thời gian build/update, posting visits, RAM | **Chưa** – Phase 2 |
| So sánh với oracle trên 10k/100k bằng loạt truy vấn lớn | Mới có từng truy vấn (`/api/compare`) – Phase 2 làm hàng loạt |

## Phase 2 trở đi (gợi ý thứ tự)

1. `Benchmark.java`: sinh 10k/100k/1M, chạy 1000+ truy vấn mô phỏng gõ từng ký tự, xuất p50/p95, thời gian build, update, posting visits, RAM → bảng + biểu đồ cho báo cáo.
2. Tối ưu prefix ngắn (ví dụ `s` mở rộng ra hàng trăm term): giới hạn/ghi nhớ kết quả theo prefix, hoặc dừng sớm khi đã đủ top-k.
3. Gập dấu tiếng Việt (`giay` khớp `giày`) – sửa `Tokenizer` và `Snippet` cùng lúc.
4. Lớp "web bán hàng Puma" bao quanh lõi: trang sản phẩm, giỏ hàng bằng linked list, Undo bằng stack, lọc khoảng giá bằng BST/AVL, hàng đợi đơn hàng.
5. Báo cáo + slide demo.
