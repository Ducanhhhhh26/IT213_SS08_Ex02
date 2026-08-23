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
     * Chien luoc 1: Token-based Chunking toi uu cho Tai lieu Loai A (Quy trinh hoan tien tung buoc).
     * Cau hinh chu trong:
     * - chunkSize: 500 tokens (vua du chua 1-2 buoc nghiep vu hoan chinh).
     * - minChunkSizeChars: 120 ky tu (tranh cat roi tieu de buoc hoac dau gach dau dong).
     * - minChunkLengthToEmbed: 5.
     * - maxNumChunks: 10000.
     * - keepSeparator: true (giu lai dau ngat dong, danh so 1., 2. tranh mat trat tu logic).
     */
    @Bean(name = "tokenSplitterForTypeA")
    public TextSplitter tokenSplitterForTypeA() {
        log.info("Dang khoi tao Bean [tokenSplitterForTypeA] - Chien luoc Token-based Chunking cho Tai lieu Loai A");
        return new TokenTextSplitter(500, 120, 5, 10000, true);
    }

    /**
     * Chien luoc 2: Header-based Chunking toi uu cho Tai lieu Loai B (Quy che van ban dai co phan cap Chuong/Dieu).
     * Tu dong phan tach tai lieu theo cac cap Header Markdown (#, ##, ###),
     * dong thoi ke thua Header vao Metadata cua tung chunk de bao toan ngu canh phan cap.
     */
    @Bean(name = "headerSplitterForTypeB")
    public DocumentTransformer headerSplitterForTypeB() {
        log.info("Dang khoi tao Bean [headerSplitterForTypeB] - Chien luoc Header-based Chunking cho Tai lieu Loai B");
        return new HeaderBasedMarkdownSplitter();
    }

    /**
     * Bo phan tach tuy bien theo Markdown Header cho tai lieu phan cap.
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

                // Neu co doan mo dau truoc Header dau tien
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
