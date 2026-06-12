package com.ssafy.bot.service;

import lombok.extern.slf4j.Slf4j;
import org.jsoup.Jsoup;
import org.jsoup.nodes.Document;
import org.jsoup.nodes.Element;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * SSAFY 공식 게시판(공지사항·FAQ)을 크롤링해 LLM 컨텍스트용 문자열을 반환한다.
 * 쿼리 필터링 없이 최신 항목을 가져오고, 관련성 판단은 LLM에 맡긴다.
 */
@Slf4j
@Service
public class SsafyCrawlService {

    private static final String USER_AGENT =
            "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0.0.0 Safari/537.36";
    private static final String SERVLET_BASE =
            "https://www.ssafy.com/ksp/servlet/";
    private static final Pattern BOARD_SEQ = Pattern.compile("goViewPage\\((\\d+)\\)");

    @Value("${app.crawl.max-results:5}")
    private int maxResults;

    /** 공지사항 + FAQ를 합쳐 최대 maxResults건의 컨텍스트 문자열 반환. 실패 시 빈 문자열. */
    public String crawl() {
        List<String> results = new ArrayList<>();
        crawlNotices(results);
        crawlFaq(results);
        return String.join("\n\n", results);
    }

    private void crawlNotices(List<String> results) {
        if (results.size() >= maxResults) return;
        try {
            Document doc = Jsoup.connect(SERVLET_BASE + "swp.board.controller.SwpBoardServlet")
                    .data("p_process", "select-board-list")
                    .data("p_tabseq", "226504")
                    .userAgent(USER_AGENT)
                    .timeout(5_000)
                    .get();

            for (Element li : doc.select("li")) {
                if (results.size() >= maxResults) break;
                Element a = li.selectFirst("span.td1 a");
                if (a == null) continue;

                Matcher m = BOARD_SEQ.matcher(a.attr("href"));
                if (!m.find()) continue;

                String detailUrl = SERVLET_BASE + "swp.board.controller.SwpBoardServlet"
                        + "?p_process=select-board-view&p_tabseq=226504&p_seq=" + m.group(1);

                results.add("[공지사항] 제목: %s\n링크: %s\n본문:\n%s"
                        .formatted(a.text().strip(), detailUrl, fetchBody(detailUrl)));
            }
        } catch (Exception e) {
            log.warn("SSAFY 공지사항 크롤링 실패: {}", e.getMessage());
        }
    }

    /** 공지사항 상세 페이지에서 div.content 본문 텍스트를 추출한다. */
    private String fetchBody(String url) {
        try {
            Document detail = Jsoup.connect(url).userAgent(USER_AGENT).timeout(5_000).get();
            Element content = detail.selectFirst("div.content");
            return content != null ? content.wholeText().strip() : "본문을 불러오지 못했습니다.";
        } catch (Exception e) {
            log.warn("공지사항 상세 본문 수집 실패 ({}): {}", url, e.getMessage());
            return "본문을 불러오지 못했습니다.";
        }
    }

    private void crawlFaq(List<String> results) {
        if (results.size() >= maxResults) return;
        try {
            Document doc = Jsoup.connect(SERVLET_BASE + "swp.faq.controller.SwpFaqServlet")
                    .data("p_process", "select-faq-list")
                    .userAgent(USER_AGENT)
                    .timeout(5_000)
                    .get();

            for (Element item : doc.select("li")) {
                if (results.size() >= maxResults) break;
                Element q = item.selectFirst("div.faq_q span.subject");
                Element a = item.selectFirst("div.faq_a div.content");
                if (q == null || a == null) continue;

                String answer = a.text().strip();
                int cutoff = answer.indexOf("1:1문의 하기");
                if (cutoff != -1) answer = answer.substring(0, cutoff).strip();

                results.add("[FAQ] Q: %s\n답변: %s".formatted(q.text().strip(), answer));
            }
        } catch (Exception e) {
            log.warn("SSAFY FAQ 크롤링 실패: {}", e.getMessage());
        }
    }
}