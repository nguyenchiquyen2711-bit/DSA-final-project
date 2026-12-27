# DSA Project – Puma Shop · Topic A01: Full-Text Search & Live Autocomplete

Cửa hàng PUMA xây trên các cấu trúc dữ liệu tự cài đặt: lõi tìm kiếm toàn văn + lớp shop (giỏ hàng, đơn hàng, cửa hàng). Chỉ cần JDK 17+, không dùng thư viện ngoài.

## Chạy

**Cách nhanh (Windows):** bấm đúp `run.bat` (hoặc `run.bat 8090` để đổi cổng). File này xoá `out`, biên dịch lại từ đầu, chạy `SelfTest` và `ShopTest`, rồi mở server và trình duyệt. Dùng đường dẫn tương đối nên chạy được cả khi thư mục có dấu cách. Dòng đầu của server phải là `shop: N fixed products` (N là số sản phẩm trong `data\puma_products.jsonl`); thấy `shop: 1500 products` (không có chữ "fixed") nghĩa là đang chạy bản cũ.

Hoặc chạy từng lệnh như dưới đây.

Chạy tất cả lệnh từ **thư mục gốc project** (server đọc `web/` và `data/` theo đường dẫn tương đối). Đặt project ở đường dẫn **không có dấu cách** (ví dụ `C:\dsa\DSA-final-project`), nếu không `javac @sources.txt` sẽ lỗi.

Windows (cmd):
```
rmdir /s /q out
dir /s /b src\*.java > sources.txt
javac -encoding UTF-8 -d out @sources.txt
java -cp out puma.SelfTest
java -cp out puma.ShopTest
java -cp out puma.Main 8080
```
Linux/macOS: `javac -encoding UTF-8 -d out $(find src -name "*.java")`, các lệnh còn lại giống trên (đổi `\` thành `/`).

Mở **http://localhost:8080/** (cửa hàng) và **http://localhost:8080/lab** (giao diện DSA Lab). `Ctrl + C` để dừng. IntelliJ: mở thư mục như Maven project (`pom.xml`), main class `puma.Main`, Working directory là thư mục gốc.

**DSA Lab (`/lab`)** là bảng điều khiển 4 tab: *Tổng quan* (5 chỉ số, biểu đồ sản phẩm theo môn, danh sách chẩn đoán tự chạy), *Benchmark* (7 truy vấn mẫu, gợi ý Trie và 5 kịch bản của cửa hàng; trung bình, p95, đối chiếu với quét tuần tự, so với lần chạy trước, xuất JSON), *Truy vấn* (tìm live kèm giải thích cách chỉ mục xử lý) và *Tài liệu* (import, thêm/sửa/xoá). Các API `/api/lab/*` chỉ đọc; riêng tab *Tài liệu* sửa chung chỉ mục với cửa hàng nên xoá hoặc sửa mã sản phẩm sẽ làm cửa hàng không tìm thấy sản phẩm đó.

**Tìm không dấu và sửa chính tả.** Bộ tách từ gấp dấu tiếng Việt (à thành a, đ thành d) cả lúc dựng chỉ mục lẫn lúc tìm, nên `giay` và `giày` cho cùng kết quả; vị trí tô sáng vẫn tính trên văn bản gốc và gợi ý khi gõ vẫn hiện có dấu. Khi một truy vấn không có kết quả, `SearchEngine.didYouMean` duyệt Trie bằng khoảng cách chỉnh sửa (có hoán vị hai ký tự kề nhau, ngưỡng 1 hoặc 2 tuỳ độ dài từ, cắt nhánh khi cả hàng DP vượt ngưỡng) và đề xuất từ gần nhất, ưu tiên từ có trong nhiều tài liệu. Hàm này chỉ chạy khi không có kết quả nên không làm chậm tìm kiếm thường.

**Đo quy mô.** `puma.Bench` dựng một chỉ mục riêng từ N tài liệu giả lập (`DataGenerator`, từ vựng phân bố Zipf cộng từ giả để từ điển lên hàng chục nghìn từ) và đo: thời gian dựng, kích thước chỉ mục, độ trễ truy vấn p50/p95/p99 trên 10 truy vấn trộn (tiền tố, từ trọn vẹn, nhiều từ, từ hiếm, không khớp), thời gian gợi ý, mức nhanh hơn so với quét tuần tự kèm kiểm tra kết quả trùng khớp, và chi phí thêm/sửa/xoá từng tài liệu (sau đó đối chiếu lại với quét tuần tự). Chạy `java -Xmx4g -cp out puma.Bench 10000 100000` để ra bảng markdown cho báo cáo, hoặc bấm tab Quy mô trong DSA Lab. 1 triệu tài liệu (tuỳ chọn): `java -Xmx8g -cp out puma.Bench 1000000`. Số đo phụ thuộc máy nên hãy ghi cấu hình CPU/RAM khi đưa vào báo cáo.

**Tài khoản, quản trị, lưu dữ liệu, thanh toán, đánh giá.** Khách vẫn mua hàng không cần đăng nhập; đăng ký để giữ giỏ hàng, yêu thích và đơn hàng theo tài khoản (giỏ hàng khách được chuyển sang tài khoản khi đăng nhập) và để viết đánh giá. Mật khẩu chỉ được lưu dưới dạng PBKDF2-HMAC-SHA256 có muối ngẫu nhiên (`Accounts`), sai 5 lần thì khoá email đó 1 phút, phiên đăng nhập chỉ nằm trong bộ nhớ (khởi động lại server là phải đăng nhập lại). Tài khoản quản trị có email `admin`; mật khẩu lấy từ `--admin-password`, biến môi trường `PUMA_ADMIN_PASSWORD`, nếu không có thì sinh ngẫu nhiên và in ra cửa sổ chạy server. Chỉ quản trị viên được xử lý hàng đợi đơn (`/api/shop/admin/*`) và sửa chỉ mục tìm kiếm (thêm/sửa/xoá/nhập tài liệu trong DSA Lab); máy chủ tự xác định người dùng từ header `X-Token`, trình duyệt không thể tự khai mã tài khoản hay vai trò. Giỏ hàng, yêu thích, đơn hàng, tài khoản và đánh giá được ghi vào `data/state/shop-state.txt` (đã có trong `.gitignore` vì chứa email, mã băm mật khẩu và địa chỉ giao hàng, đừng đưa lên GitHub); tồn kho và hàng đợi được dựng lại từ các đơn khi khởi động. Khi đặt hàng chọn một trong các phương thức: thanh toán khi nhận hàng, chuyển khoản, thẻ (chỉ ghi nhận lựa chọn, không thu tiền thật) hoặc thanh toán tại cửa hàng (chỉ khi nhận tại cửa hàng).

Tuỳ chọn của `puma.Main`: `[port]`, `--products <file>` (danh mục sản phẩm khác), `--docs <file.jsonl|csv>` (nạp thêm tài liệu cho lõi tìm kiếm, dùng khi đo tải lớn). Tạo file lớn bằng `java -cp out puma.data.DataGenerator 100000 data\search_documents.jsonl`; các file `data/*.jsonl|csv` đó bị `.gitignore` bỏ qua nên phải tự sinh lại trên mỗi máy.

## Dữ liệu sản phẩm

Cửa hàng đọc danh mục từ `data/puma_products.jsonl` (file này được Git theo dõi).

- Chưa có file: lần chạy đầu tự sinh 1.500 sản phẩm **mẫu** (`Seed.products(1500, 2026)`) và lưu vào file đó; các lần sau đọc lại đúng file, nên danh mục không đổi giữa các lần chạy.
- Định dạng nhận: **JSONL** (mỗi dòng một sản phẩm), hoặc **một khối JSON** `{"items":[...]}` / mảng `[...]` (ví dụ lưu từ `/api/shop/products`). Chương trình tự nhận ra, JSON sai cú pháp sẽ báo vị trí ký tự lỗi.
- Trường: `sku` (bắt buộc, không trùng), `name`, `category` (`Shoes`/`Clothing`/`Accessories`), `gender`, `sport`, `description`, `colors`, `sizes`, `price`, `sale` (giá sau giảm, 0 = không giảm), `rating`, `reviews`, `releaseRank`, `isNew`, `image`, `url`. Trường `discount` (nếu có) bị bỏ qua, % giảm được tính lại từ `price` và `sale`.
- Giá trị thiếu được điền sẵn: `gender` → `Unisex`; `sizes` → bộ size mặc định theo loại (giày 38–45, quần áo XS–XXL, phụ kiện One Size; **tồn kho là dữ liệu giả lập**); `releaseRank` → xem mục *Hàng mới về* bên dưới; `rating`/`reviews` → 0 (giao diện ẩn số sao khi chưa có đánh giá).
- Ảnh: dùng ảnh trong `web/images/` nếu có (xem `web/images/README.txt` về cách đặt tên), nếu không thì dùng link `image` (`https://...`, cần Internet), nếu không nữa thì dùng hình vẽ SVG có sẵn. Ảnh và link từ vn.puma.com thuộc bản quyền PUMA, chỉ dùng cho mục đích học tập và nên ghi nguồn trong báo cáo.

### Hàng mới về, thứ tự "Mới nhất" và cách thêm sản phẩm

- Trang **MỚI VỀ** (và ô *Chỉ hàng mới về* ở thanh lọc) chỉ hiện sản phẩm có `"isNew": true`, sắp xếp mới nhất trước.
  Muốn một sản phẩm xuất hiện ở đó chỉ cần đặt `isNew` là `true`; bỏ cờ thì nó biến mất khỏi trang. Nếu sản phẩm vừa mới
  vừa giảm giá, thẻ hiện cả hai nhãn (`-30%` và `Mới`).
- `releaseRank` (số lớn hơn = mới hơn) quyết định thứ tự khi chọn "Mới nhất". Quy tắc khi không ghi `releaseRank`:
  nếu **cả file** không dòng nào có thì dòng đầu là mới nhất (như các bản trước); nếu file đã có `releaseRank` thì dòng nào thiếu
  được coi là **mới hơn tất cả**, dòng sau mới hơn dòng trước. Vì vậy thêm sản phẩm bằng cách **chép thêm một dòng vào cuối file**
  là đủ, không cần tính số thứ tự.
- Ví dụ một dòng tối thiểu (các trường còn lại tự điền mặc định):
  `{"sku":"ABC_01","name":"Giày thể thao ABC","category":"Shoes","gender":"Men","sport":"Running","price":2500000,"isNew":true}`

### Sản phẩm mẫu (để thử tải, demo)

`data/puma_products.jsonl` hiện có **62 sản phẩm thật + 1.000 sản phẩm mẫu** (SKU bắt đầu bằng `SMP`, tên và mô tả tiếng Việt,
khoảng 15% là hàng mới, khoảng 22% giảm giá, hàng mới không giảm giá, không có ảnh nên giao diện dùng hình vẽ SVG).
Đây là **dữ liệu tự sinh, không phải dữ liệu của PUMA**; nên nêu rõ trong báo cáo.

```
java -cp out puma.data.SampleProducts            (đặt lại bộ mẫu về 1000 sản phẩm)
java -cp out puma.data.SampleProducts 5000       (5000 sản phẩm mẫu)
java -cp out puma.data.SampleProducts 0          (gỡ hết mẫu, chỉ còn sản phẩm thật)
```

Chạy lại lệnh sẽ **thay** bộ mẫu cũ chứ không cộng dồn, cùng `--seed` thì ra cùng bộ mẫu, sản phẩm thật được giữ nguyên và luôn
nằm trên cùng khi sắp xếp "Mới nhất". Lần chạy đầu tạo `data/puma_products.jsonl.bak` (bản gốc). Sau khi đổi dữ liệu,
**khởi động lại server** (không cần biên dịch lại).

### Gán ảnh cho sản phẩm chưa có ảnh (tuỳ chọn)

Sản phẩm mẫu không có ảnh nên giao diện dùng hình vẽ SVG. Nếu muốn có ảnh minh hoạ, chạy công cụ độc lập (JDK 11+, không cần biên dịch cả project):

```
java tools/FillImages.java data/puma_products.jsonl data/puma_products_filled.jsonl
```

Công cụ **không tải ảnh và không gọi mạng**: chỉ chép link ảnh có sẵn của sản phẩm thật sang sản phẩm cùng loại/môn/giới tính
(ưu tiên khớp cao nhất, xem chú thích đầu file). Sản phẩm được gán ảnh có thêm `imageIsPlaceholder`, `imageSourceSku`,
`imageMatchLevel`; link trang sản phẩm `url` giữ nguyên. File gốc không bị sửa: kiểm tra file `_filled`, rồi đổi tên thành
`puma_products.jsonl` (hoặc chạy `puma.Main --products data/puma_products_filled.jsonl`) nếu muốn dùng. Ảnh mượn chỉ để minh hoạ,
cần nêu rõ là ảnh minh hoạ trong báo cáo.

## Cấu trúc

| Package | Nội dung | Kiến thức DSA |
|---|---|---|
| `puma.ds` | `IntList` (mảng động), `StringIntMap` (hash map, chaining bằng linked list), `TopK` (binary min-heap giới hạn k) | Dynamic array, linked list, hash table, heap |
| `puma.index` | `Trie` (con sắp xếp + binary search), `PostingList` (mảng id tăng dần), `InvertedIndex`, `DocStore` | Trie, binary search, inverted index |
| `puma.search` | `QueryParser`, `SearchEngine`, `Snippet`, `BruteForceSearcher` (oracle) | Giao posting list, top-k |
| `puma.data` | `JsonLite`, `DataLoader` (JSONL/CSV), `DataGenerator`, `SampleProducts` (sản phẩm mẫu cho cửa hàng) | Parsing |
| `tools/FillImages.java` | Công cụ độc lập (tuỳ chọn): gán link ảnh cho sản phẩm chưa có ảnh (xem mục *Gán ảnh cho sản phẩm chưa có ảnh*) | |
| `puma.web` | `Server` (JDK `HttpServer`, REST + GUI), `LabApi` (`/api/lab/overview`, `/api/lab/bench`, `/api/lab/explain`: chỉ đọc, phục vụ bảng điều khiển) | |
| `web/index.html` | DSA Lab dạng bảng điều khiển 4 tab: Tổng quan, Benchmark, Truy vấn (tìm live + giải thích), Tài liệu (import, thêm/sửa/xoá) | |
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
| So sánh với oracle trên 10k/100k bằng loạt truy vấn lớn | Đã có: tab Quy mô của DSA Lab (`/api/lab/scale`) hoặc `java -Xmx4g -cp out puma.Bench 10000 100000`; 1 triệu là tuỳ chọn (cần nhiều RAM) |

## Phase 2 trở đi (gợi ý thứ tự)

1. `Benchmark.java`: sinh 10k/100k/1M, chạy 1000+ truy vấn mô phỏng gõ từng ký tự, xuất p50/p95, thời gian build, update, posting visits, RAM → bảng + biểu đồ cho báo cáo.
2. Tối ưu prefix ngắn (ví dụ `s` mở rộng ra hàng trăm term): giới hạn/ghi nhớ kết quả theo prefix, hoặc dừng sớm khi đã đủ top-k.
3. Gập dấu tiếng Việt (`giay` khớp `giày`) – sửa `Tokenizer` và `Snippet` cùng lúc.
4. ~~Lớp web bán hàng Puma~~ → **đã làm ở Phase 1.5 (bên dưới)**.
5. Báo cáo + slide demo.

## Phase 1.5 – Lớp cửa hàng Puma (mới)

Test: `java -cp out puma.ShopTest` (54 kiểm tra) + `puma.SelfTest` (25).

| Phần | Tính năng giống app Puma | Cấu trúc dữ liệu | File |
|---|---|---|---|
| 1. Sản phẩm | Lưới sản phẩm, danh mục/môn/giới tính, lọc khoảng giá, giảm giá %, nhãn MỚI, đánh giá, sắp xếp, phân trang, "có thể bạn cũng thích" | **AVL** (khoảng giá O(log n+m)), **merge sort** ổn định, hash map sku→slot | `ds/Avl`, `ds/Sort`, `shop/Catalog`, `shop/Seed` |
| 2. Cửa hàng | Store locator theo khoảng cách, tìm cửa hàng theo chữ, tồn kho theo size ở từng cửa hàng | haversine + merge sort; **lõi full-text dùng lần 2** cho tìm cửa hàng; hash map tồn kho | `shop/Store`, `shop/Inventory`, `ShopService.nearest` |
| 3. Giỏ hàng | Chọn size, giới hạn 10/mục và theo tồn kho, mã PUMA10/FREESHIP/WELCOME100, thanh miễn phí ship, **Hoàn tác** | **Linked list** (dòng giỏ), **Stack** (undo) | `shop/Cart`, `shop/Promo`, `ds/Stack` |
| 4. Đơn hàng | Giao tận nơi hoặc Click & Collect, giữ hàng khi đặt, huỷ đơn trả hàng về kho, lịch sử đơn | **Queue** vòng (FIFO), lazy deletion cho đơn đã huỷ | `shop/Order`, `ds/Queue` |
| 5. Giao diện | Gợi ý tìm kiếm khi gõ (từ + sản phẩm), yêu thích, đã xem gần đây | Trie `suggest()` + **TopK heap** theo document frequency | `web/shop.html`, `web/ShopApi` |

Lưu ý: nếu dùng danh mục mẫu thì 1.500 sản phẩm và 11 cửa hàng là **dữ liệu tự sinh**, không phải dữ liệu chính thức của PUMA. Danh mục sản phẩm được lưu trong `data/puma_products.jsonl`; giỏ hàng, đơn hàng, tồn kho và yêu thích nằm trong RAM nên mất khi khởi động lại. Chưa làm: đăng nhập thật, thanh toán thật.

## Thay đổi ở phiên bản v5

- **Dữ liệu**: `data/puma_products.jsonl` có **62 sản phẩm thật** từ vn.puma.com
  (30 giày + 32 quần áo nam / nữ / unisex). Đã bỏ toàn bộ phần **Trẻ em** (dữ liệu, menu, bộ lọc giới tính).
  Ảnh và đường dẫn sản phẩm lấy từ images.puma.com / vn.puma.com; giá chỉ đúng tại thời điểm thu thập.
- **Giao diện nền trắng**: bỏ chế độ tối tự động (`prefers-color-scheme: dark`) ở `web/shop.html`, `web/index.html`.
- **Banner trang chủ** dùng `web/images/hero.jpg` (**2560x960**, tỉ lệ 8:3). Ảnh gốc nhỏ nên đã được
  phóng to bằng mô hình EDSR x4, khử nhiễu nén và làm nét cạnh. Muốn đổi banner: thay `hero.jpg`
  bằng ảnh cùng tỉ lệ 8:3 (khuyến nghị >= 2560x960), hoặc dán link vào `HERO_URLS` trong `web/shop.html`,
  hoặc thêm `hero_2.jpg` để ghép đôi. Chữ banner sửa ở dòng `TEXT.hero = { ... }`.
- **Font chữ**: dùng **Barlow Condensed** (SIL OFL 1.1) lưu cục bộ trong `web/fonts/` (có subset `vietnamese`,
  hiển thị đủ dấu như Ẫ, Ể, Ộ, Ọ; chạy được cả khi không có Internet). Tiêu đề banner: 900 Italic, viết hoa.
  Font Inter vẫn nạp từ Google Fonts (không bắt buộc, có font hệ thống dự phòng).
- Đã kiểm thử: biên dịch JDK 17, `SelfTest` 25/25, `ShopTest` 41/41, và chạy trang trên Chromium thật
  (1920, 1366, 1440 retina, 390 mobile; tìm kiếm, mở sản phẩm, thêm giỏ hàng, nút MUA NGAY).
- Ảnh banner là tranh minh hoạ lấy từ Pinterest, chưa rõ giấy phép: nên thay bằng ảnh tự có hoặc ảnh miễn phí
  (Unsplash, Pexels) trước khi công bố.

## Thay đổi ở phiên bản v6

- **"Mới về" lọc theo cờ `isNew`** (trước đây chỉ sắp xếp nên hàng giảm giá cũng lên đầu). Thêm ô lọc *Chỉ hàng mới về*,
  chip bộ lọc, tiêu đề "Hàng mới về"; API `GET /api/shop/products?isNew=1`. Thẻ sản phẩm vừa mới vừa giảm giá hiện cả hai nhãn.
- **Quy tắc `releaseRank` mới** để thêm dữ liệu dễ hơn: dòng thiếu `releaseRank` trong file đã có thứ hạng được coi là mới nhất.
- **Công cụ `puma.data.SampleProducts`**: thêm, thay hoặc gỡ sản phẩm mẫu (xem mục *Sản phẩm mẫu*). Danh mục hiện có 1.062 sản phẩm.
- `data/puma_products.jsonl` được ghi lại theo dạng JSONL (mỗi dòng một sản phẩm) và có sẵn `releaseRank`; 62 sản phẩm thật giữ nguyên nội dung.
- Kiểm thử: `SelfTest` 25/25, `ShopTest` 54/54 (13 bài mới cho bộ lọc, bộ sinh mẫu, gộp dữ liệu và quy tắc `releaseRank`),
  và chạy trang trên Chromium thật (MỚI VỀ, ô lọc, chip, kết hợp với giảm giá và tìm kiếm).

## Tích hợp và tải đủ 162 ảnh sản phẩm

Trong thư mục dự án, chạy:

```bat
py download_product_images.py
```

Công cụ đọc 100 nguồn từ `data/PUMA_ADDITIONAL_100_IMAGE_SOURCES.jsonl`, thêm 100 SKU chưa có vào `data/puma_products.jsonl`, sau đó tải ảnh theo từng SKU vào `web/images/`. Ảnh 62 sản phẩm cũ và 100 sản phẩm bổ sung được lưu riêng; 1.000 SKU `SMP` không được gán ảnh. Có thể chạy lại lệnh để tải lại những ảnh bị lỗi. Báo cáo kết quả nằm ở `IMAGE_DOWNLOAD_REPORT.txt`.

**Lưu ý về dữ liệu:** file nguồn 100 sản phẩm chỉ cung cấp SKU, tên và URL, không cung cấp giá, đánh giá hay size. Giá của 100 dòng thêm vào là giá demo ước tính theo danh mục (được ghi chú trong mô tả sản phẩm), không phải giá niêm yết đã xác minh từ PUMA.
