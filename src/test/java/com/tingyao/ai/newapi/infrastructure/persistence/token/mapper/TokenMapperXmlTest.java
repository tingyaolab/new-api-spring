package com.tingyao.ai.newapi.infrastructure.persistence.token.mapper;

import java.io.InputStream;
import javax.xml.parsers.DocumentBuilderFactory;
import org.junit.jupiter.api.Test;
import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.NodeList;

import static org.assertj.core.api.Assertions.assertThat;

/** 固定令牌额度 SQL 的访问时间更新契约。 */
class TokenMapperXmlTest {

    private static final String MAPPER_RESOURCE = "mapper/TokenMapper.xml";
    private static final String ACCESSED_TIME_SQL = "accessed_time = UNIX_TIMESTAMP()";

    @Test
    void quotaUpdatesShouldRefreshAccessedTime() throws Exception {
        Document mapperDocument = loadMapperDocument();

        assertThat(findUpdateSql(mapperDocument, "reserveQuota")).contains(ACCESSED_TIME_SQL);
        assertThat(findUpdateSql(mapperDocument, "refundQuota")).contains(ACCESSED_TIME_SQL);
    }

    /** 禁止加载 MyBatis 外部 DTD，测试只解析本地映射文件。 */
    private Document loadMapperDocument() throws Exception {
        DocumentBuilderFactory documentBuilderFactory = DocumentBuilderFactory.newInstance();
        documentBuilderFactory.setFeature(
                "http://apache.org/xml/features/nonvalidating/load-external-dtd", false);
        try (InputStream inputStream = getClass().getClassLoader().getResourceAsStream(MAPPER_RESOURCE)) {
            assertThat(inputStream).isNotNull();
            return documentBuilderFactory.newDocumentBuilder().parse(inputStream);
        }
    }

    private String findUpdateSql(Document mapperDocument, String updateId) {
        NodeList updates = mapperDocument.getElementsByTagName("update");
        for (int index = 0; index < updates.getLength(); index++) {
            Element update = (Element) updates.item(index);
            if (updateId.equals(update.getAttribute("id"))) {
                return update.getTextContent();
            }
        }
        return "";
    }
}
