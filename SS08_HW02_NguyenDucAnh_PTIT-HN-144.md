# BÁO CÁO THỰC HÀNH BÀI 2: CHIẾN LƯỢC CHUNKING TỐI ƯU CHO TÀI LIỆU CRM

Mã sinh viên / Định danh: Phạm Việt An - PTIT-HN-144
Dự án: Rikkei CRM Ticket Assistant (Giai đoạn 2 — Implementation)
Project: SS08_HW02_PhamVietAn_PTIT-HN-144

---

## 1. Tổng Quan Về Chiến Lược Chunking Cho Hệ Thống CRM

Trong hệ thống CRM của Rikkei Retail, tài liệu nghiệp vụ được phân thành hai nhóm cấu trúc đặc thù:
- **Tài liệu Loại A (Quy trình hoàn tiền, xử lý khiếu nại)**: Có cấu trúc tuần tự từng bước chặt chẽ (Bước 1, Bước 2, Bước 3...). Đặc điểm là tính liên kết logic và phụ thuộc thời gian cao. Nếu bị cắt ngang giữa chừng của một bước, thông tin hành động sẽ bị sai lệch hoặc mất ngữ cảnh.
- **Tài liệu Loại B (Quy chế khách hàng thân thiết, chính sách chung)**: Có cấu trúc phân cấp văn bản dài theo đề mục lớn (`# Chương I`, `## Điều 1`, `## Điều 2`...). Đặc điểm là mỗi Điều khoản là một đơn vị ngữ nghĩa độc lập với phạm vi áp dụng cụ thể.

Mục tiêu là thiết kế cấu hình phân đoạn phù hợp cho từng loại tài liệu nhằm tối ưu hóa độ chính xác khi truy vấn vector.

---

## 2. Mã Nguồn Cấu Hình Java: ChunkingConfig.java

```java
package crou.pva.ss08_hw02_phamvietan_ptithn144.config;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.ai.document.Document;
import org.springframework.ai.document.DocumentTransformer;
import org.springframework.ai.transformer.splitter.TextSplitter;
import org.springframework.ai.transformer.splitter.TokenTextSplitter;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

@Configuration
public class ChunkingConfig {

    private static final Logger log = LoggerFactory.getLogger(ChunkingConfig.class);

    /**
     * Chiến lược 1: Token-based Chunking tối ưu cho Tài liệu Loại A (Quy trình hoàn tiền từng bước).
     * Cấu hình chú trọng:
     * - chunkSize = 500 tokens: Đủ dung lượng chứa trọn vẹn 1-2 bước nghiệp vụ hoàn chỉnh.
     * - minChunkSizeChars = 120 ký tự: Tránh cắt rời tiêu đề bước hoặc dấu gạch đầu dòng lẻ loi.
     * - minChunkLengthToEmbed = 5 ký tự.
     * - maxNumChunks = 10000.
     * - keepSeparator = true: Giữ nguyên ký tự ngắt dòng, đánh số 1., 2. tránh mất trật tự logic.
     */
    @Bean(name = "tokenSplitterForTypeA")
    public TextSplitter tokenSplitterForTypeA() {
        log.info("Đang khởi tạo Bean [tokenSplitterForTypeA] - Chiến lược Token-based Chunking cho Tài liệu Loại A");
        return new TokenTextSplitter(500, 120, 5, 10000, true);
    }

    /**
     * Chiến lược 2: Header-based Chunking tối ưu cho Tài liệu Loại B (Quy chế văn bản dài có phân cấp Chương/Điều).
     * Tự động phân tách tài liệu theo ranh giới các thẻ Header Markdown (#, ##, ###),
     * đồng thời kế thừa tên Header vào Metadata của từng chunk để bảo toàn ngữ cảnh phân cấp.
     */
    @Bean(name = "headerSplitterForTypeB")
    public DocumentTransformer headerSplitterForTypeB() {
        log.info("Đang khởi tạo Bean [headerSplitterForTypeB] - Chiến lược Header-based Chunking cho Tài liệu Loại B");
        return new HeaderBasedMarkdownSplitter();
    }

    /**
     * Bộ phân tách tùy biến theo Markdown Header cho tài liệu phân cấp
     */
    public static class HeaderBasedMarkdownSplitter implements DocumentTransformer {
        private static final Pattern HEADER_PATTERN = Pattern.compile("(?m)^(#{1,3})\\s+(.+)$");

        @Override
        public List<Document> apply(List<Document> documents) {
            List<Document> result = new ArrayList<>();

            for (Document parentDoc : documents) {
                String content = parentDoc.getContent();
                Matcher matcher = HEADER_PATTERN.matcher(content);

                List<Integer> splitIndices = new ArrayList<>();
                List<String> headerTitles = new ArrayList<>();
                List<Integer> headerLevels = new ArrayList<>();

                while (matcher.find()) {
                    splitIndices.add(matcher.start());
                    headerLevels.add(matcher.group(1).length());
                    headerTitles.add(matcher.group(2).trim());
                }

                if (splitIndices.isEmpty()) {
                    result.add(parentDoc);
                    continue;
                }

                // Xử lý đoạn mở đầu (nếu có trước Header đầu tiên)
                if (splitIndices.get(0) > 0) {
                    String preamble = content.substring(0, splitIndices.get(0)).trim();
                    if (!preamble.isEmpty()) {
                        Map<String, Object> meta = new HashMap<>(parentDoc.getMetadata());
                        meta.put("section_title", "Preamble");
                        meta.put("header_level", 0);
                        result.add(new Document(preamble, meta));
                    }
                }

                for (int i = 0; i < splitIndices.size(); i++) {
                    int start = splitIndices.get(i);
                    int end = (i + 1 < splitIndices.size()) ? splitIndices.get(i + 1) : content.length();
                    String sectionContent = content.substring(start, end).trim();

                    if (!sectionContent.isEmpty()) {
                        Map<String, Object> meta = new HashMap<>(parentDoc.getMetadata());
                        meta.put("section_title", headerTitles.get(i));
                        meta.put("header_level", headerLevels.get(i));
                        result.add(new Document(sectionContent, meta));
                    }
                }
            }
            return result;
        }
    }
}
```

---

## 3. Bảng So Sánh Chi Tiết Chiến Lược Chunking

| Tiêu Chí So Sánh | Token-based Chunking (Loại A) | Header-based Chunking (Loại B) |
| :--- | :--- | :--- |
| **Nguyên lý hoạt động** | Phân cắt văn bản thành từng khối có độ dài cố định tính theo số lượng Token (ví dụ: 500 tokens). | Phân cắt văn bản dựa trên ranh giới các thẻ cấu trúc Markdown (`#`, `##`, `###`). |
| **Ứng dụng tối ưu nhất** | **Tài liệu Loại A**: Quy trình tuần tự, các bước thực hiện không có phân cấp sâu nhưng cần kiểm soát độ dài phù hợp với Context. | **Tài liệu Loại B**: Quy chế tổ chức, điều lệ chính sách khách hàng thân thiết, văn bản pháp lý chia thành Chương/Điều. |
| **Ưu điểm đối với Loại A** | Đảm bảo kích thước chunk đồng nhất, kiểm soát chính xác dung lượng Context Window trong Prompt. | Nếu áp dụng cho Loại A: Có thể tạo ra nhiều chunk quá ngắn (mỗi bước nhỏ là một header), làm phân mảnh dữ liệu. |
| **Nhược điểm đối với Loại A** | Nếu không cấu hình `minChunkSizeChars` và `keepSeparator`, có thể cắt ngang một câu nghiệp vụ giữa Bước 1 và Bước 2. | Không giới hạn được độ dài token nếu một bước có mô tả rất dài mà không chia nhỏ tiêu đề. |
| **Ưu điểm đối với Loại B** | Đơn giản, dễ cấu hình và tính toán dung lượng vector. | **Bảo toàn trọn vẹn 100% ngữ nghĩa**: Mỗi Điều/Chương nằm gọn trong một chunk độc lập kèm metadata tiêu đề phân cấp. |
| **Nhược điểm đối với Loại B** | Dễ cắt ngang lưng chừng giữa Điều 1 và Điều 2 vào cùng một chunk, gây nhiễu khi tìm kiếm thông tin theo Điều khoản. | Nếu một Chương quá dài (hàng nghìn từ không có tiêu đề con), chunk có thể vượt quá giới hạn token của mô hình embedding. |

---

## 4. Phân Tích Cơ Chế Bảo Vệ Ngữ Cảnh (Context Preservation)

Thiết kế chunking hiện đại yêu cầu bảo vệ ngữ cảnh thông qua 3 trụ cột kỹ thuật:

1. **Kiểm soát độ dài tối thiểu (`minChunkSizeChars = 120`)**:
   - Ngăn chặn tình trạng phát sinh các đoạn văn bản "mồ côi" (orphaned fragments) chỉ chứa một dòng tiêu đề hoặc danh sách cụt.
   - Bắt buộc mỗi chunk nạp vào `VectorStore` phải có đầy đủ cấu trúc câu (chủ ngữ, vị ngữ, điều kiện áp dụng), giúp mô hình embedding trích xuất vector ngữ nghĩa chính xác.

2. **Bảo tồn dấu phân cách và cấu trúc (`keepSeparator = true`)**:
   - Đối với tài liệu quy trình tuần tự (Loại A), các ký tự xuống dòng (`\n`), số thứ tự (`1.`, `2.`), ký hiệu bullet point (`-`) đóng vai trò là các neo cú pháp quan trọng.
   - Việc giữ nguyên các ký tự này giúp LLM hiểu rõ thứ tự trước - sau của từng thao tác nghiệp vụ, tránh đảo lộn thứ tự giải quyết ticket.

3. **Kế thừa siêu dữ liệu phân cấp (Hierarchical Metadata Enrichment)**:
   - Trong chiến lược Header-based (Loại B), mỗi chunk được tự động đính kèm `section_title` và `header_level`.
   - Khi Retriever truy xuất thông tin, Prompt không chỉ nhận đoạn text thô mà còn nhận kèm tiêu đề bối cảnh (ví dụ: `section_title: Điều 1: Hạng Hội viên Bạc`). Điều này ngăn chặn hoàn toàn việc LLM nhầm lẫn quyền lợi giữa Hạng Bạc và Hạng Vàng.

---

## 5. Minh Chứng Chạy Thực Tế (Console Execution Logs)

Dưới đây là nhật ký console ghi nhận khi chạy kiểm thử `ChunkingServiceTest` xác nhận cả 2 Bean TextSplitter hoạt động chính xác:

```text
2026-08-23T21:22:50.702+07:00  INFO 10640 --- [SS08_HW02_PhamVietAn_PTIT-HN-144] [    Test worker] c.p.s.config.ChunkingConfig              : Dang khoi tao Bean [tokenSplitterForTypeA] - Chien luoc Token-based Chunking cho Tai lieu Loai A
2026-08-23T21:22:50.814+07:00  INFO 10640 --- [SS08_HW02_PhamVietAn_PTIT-HN-144] [    Test worker] c.p.s.config.ChunkingConfig              : Dang khoi tao Bean [headerSplitterForTypeB] - Chien luoc Header-based Chunking cho Tai lieu Loai B
2026-08-23T21:22:51.323+07:00  INFO 10640 --- [SS08_HW02_PhamVietAn_PTIT-HN-144] [    Test worker] c.p.s.ChunkingServiceTest                : Started ChunkingServiceTest in 1.546 seconds (process running for 2.737)

ChunkingServiceTest > Kiem thu dang ky Beans va thuc thi Chunking cho Tai lieu Loai A va Loai B STANDARD_OUT
2026-08-23T21:22:52.121+07:00  INFO 10640 --- [SS08_HW02_PhamVietAn_PTIT-HN-144] [    Test worker] c.p.s.ChunkingServiceTest                : ================================================================================
2026-08-23T21:22:52.121+07:00  INFO 10640 --- [SS08_HW02_PhamVietAn_PTIT-HN-144] [    Test worker] c.p.s.ChunkingServiceTest                : KIEM THU 1: CHUNKING CHO TAI LIEU LOAI A (QUY TRINH HOAN TIEN - TUNG BUOC)
2026-08-23T21:22:52.121+07:00  INFO 10640 --- [SS08_HW02_PhamVietAn_PTIT-HN-144] [    Test worker] c.p.s.ChunkingServiceTest                : ================================================================================
2026-08-23T21:22:52.122+07:00  INFO 10640 --- [SS08_HW02_PhamVietAn_PTIT-HN-144] [    Test worker] c.p.s.service.ChunkingService            : Thuc hien Token-based Chunking cho Tai lieu Loai A (Quy trinh tung buoc)...
2026-08-23T21:22:52.133+07:00  INFO 10640 --- [SS08_HW02_PhamVietAn_PTIT-HN-144] [    Test worker] c.p.s.service.ChunkingService            : Ket qua: Tao ra 1 chunks voi kich thuoc token va minChunkSizeChars duoc kiem soat.
2026-08-23T21:22:52.137+07:00  INFO 10640 --- [SS08_HW02_PhamVietAn_PTIT-HN-144] [    Test worker] c.p.s.ChunkingServiceTest                : Chunk Loai A [1/1]: do dai = 645 ky tu | Noi dung:
# QUY TRINH HOAN TIEN TICKET - LOAI A

## Buoc 1: Kiem tra dieu kien tra hang
Nhan vien kiem tra san pham phai con nguyen seal, chua qua su dung trong vong 7 ngay ke tu ngay nhan hang tren he thong ERP.

## Buoc 2: Lap phieu yeu cau hoan tien
Nhan vien nhap ma ticket REF-2026, ghi ro ly do tra hang va thong tin tai khoan ngan hang thu huong cua khach hang.

## Buoc 3: Phe duyet boi Quan ly
Quan ly ca kiem tra doi chieu hoa don dien tu va phe duyet han muc hoan tien trong vong 2 gio lam viec.

## Buoc 4: Giai ngan qua Gateway
Phong Ke toan thuc hien lenh chuyen tien qua Payment Gateway va he thong tu dong gui SMS bien nhan cho khach hang.

2026-08-23T21:22:52.137+07:00  INFO 10640 --- [SS08_HW02_PhamVietAn_PTIT-HN-144] [    Test worker] c.p.s.ChunkingServiceTest                : ================================================================================
2026-08-23T21:22:52.137+07:00  INFO 10640 --- [SS08_HW02_PhamVietAn_PTIT-HN-144] [    Test worker] c.p.s.ChunkingServiceTest                : KIEM THU 2: CHUNKING CHO TAI LIEU LOAI B (QUY CHE LOYALTY - PHAN CAP DE MUC)
2026-08-23T21:22:52.137+07:00  INFO 10640 --- [SS08_HW02_PhamVietAn_PTIT-HN-144] [    Test worker] c.p.s.ChunkingServiceTest                : ================================================================================
2026-08-23T21:22:52.138+07:00  INFO 10640 --- [SS08_HW02_PhamVietAn_PTIT-HN-144] [    Test worker] c.p.s.service.ChunkingService            : Thuc hien Header-based Chunking cho Tai lieu Loai B (Quy che phan cap Chuong/Dieu)...
2026-08-23T21:22:52.139+07:00  INFO 10640 --- [SS08_HW02_PhamVietAn_PTIT-HN-144] [    Test worker] c.p.s.service.ChunkingService            : Ket qua: Tao ra 6 chunks theo phan cap Header Markdown kem Metadata.
2026-08-23T21:22:52.140+07:00  INFO 10640 --- [SS08_HW02_PhamVietAn_PTIT-HN-144] [    Test worker] c.p.s.ChunkingServiceTest                : Chunk Loai B [1/6]: Section = 'QUY CHE KHACH HANG THAN THIET RIKKEI RETAIL - LOAI B' | Level = 1 | Noi dung:
# QUY CHE KHACH HANG THAN THIET RIKKEI RETAIL - LOAI B
2026-08-23T21:22:52.140+07:00  INFO 10640 --- [SS08_HW02_PhamVietAn_PTIT-HN-144] [    Test worker] c.p.s.ChunkingServiceTest                : Chunk Loai B [2/6]: Section = 'Chuong I: Quy dinh chung ve hang thanh vien' | Level = 2 | Noi dung:
## Chuong I: Quy dinh chung ve hang thanh vien
Quy che nay ap dung cho toan bo khach hang ca nhan va doanh nghiep tham gia chuong trinh tich diem loyalty tai he thong Rikkei Retail.
2026-08-23T21:22:52.140+07:00  INFO 10640 --- [SS08_HW02_PhamVietAn_PTIT-HN-144] [    Test worker] c.p.s.ChunkingServiceTest                : Chunk Loai B [3/6]: Section = 'Dieu 1: Hang Hoi vien Bac (Silver Member)' | Level = 2 | Noi dung:
## Dieu 1: Hang Hoi vien Bac (Silver Member)
Khach hang tich luy chi tieu tu 5.000.000 VND/nam duoc cap hang Bac. Huong quyen loi giam 3% tren moi hoa don va nhan qua sinh nhat 200.000 VND.
2026-08-23T21:22:52.140+07:00  INFO 10640 --- [SS08_HW02_PhamVietAn_PTIT-HN-144] [    Test worker] c.p.s.ChunkingServiceTest                : Chunk Loai B [4/6]: Section = 'Dieu 2: Hang Hoi vien Vang (Gold Member)' | Level = 2 | Noi dung:
## Dieu 2: Hang Hoi vien Vang (Gold Member)
Khach hang tich luy chi tieu tu 20.000.000 VND/nam duoc nang len hang Vang. Huong quyen loi giam 7% truc tiep va mien phi van chuyen toan quoc.
2026-08-23T21:22:52.140+07:00  INFO 10640 --- [SS08_HW02_PhamVietAn_PTIT-HN-144] [    Test worker] c.p.s.ChunkingServiceTest                : Chunk Loai B [5/6]: Section = 'Chuong II: Quy dinh ve tich luy va su dung diem thuong' | Level = 2 | Noi dung:
## Chuong II: Quy dinh ve tich luy va su dung diem thuong
Diem thuong tich luy co gia tri su dung trong vong 12 thang ke tu ngay phat sinh giao dich.
2026-08-23T21:22:52.140+07:00  INFO 10640 --- [SS08_HW02_PhamVietAn_PTIT-HN-144] [    Test worker] c.p.s.ChunkingServiceTest                : Chunk Loai B [6/6]: Section = 'Dieu 3: Quy doi diem sang voucher giam gia' | Level = 2 | Noi dung:
## Dieu 3: Quy doi diem sang voucher giam gia
Moi 1.000 diem loyalty tuong duong 10.000 VND tien mat, duoc su dung de thanh toan truc tiep hoac quy doi thanh voucher mua sắm tren he thong.
2026-08-23T21:22:52.141+07:00  INFO 10640 --- [SS08_HW02_PhamVietAn_PTIT-HN-144] [    Test worker] c.p.s.ChunkingServiceTest                : Ket qua: Ca 2 Bean TextSplitter deu duoc dang ky thanh cong vao Spring Context va hoat dong chuan xac!

BUILD SUCCESSFUL in 15s
```
