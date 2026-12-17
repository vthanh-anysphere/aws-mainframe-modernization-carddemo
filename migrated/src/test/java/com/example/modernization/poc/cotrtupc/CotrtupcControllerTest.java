package com.example.modernization.poc.cotrtupc;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

class CotrtupcControllerTest {

    final ObjectMapper json = new ObjectMapper();
    InMemoryCotrtupcTransactionTypeRepository db;
    MockMvc mvc;

    @BeforeEach
    void setUp() {
        db = new InMemoryCotrtupcTransactionTypeRepository().row("01", CotrtupcTest.pad("Purchase", 50));
        mvc = MockMvcBuilders.standaloneSetup(new CotrtupcController(new Cotrtupc(db, CotrtupcTest.CLOCK))).build();
    }

    JsonNode send(ObjectNode body) throws Exception {
        String reply = mvc.perform(post("/api/cics/CTTU").contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(body)))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        return json.readTree(reply);
    }

    ObjectNode next(JsonNode previous, String aid) {
        ObjectNode body = json.createObjectNode();
        body.put("aid", aid);
        body.set("commarea", previous.get("commarea"));
        body.set("programState", previous.get("programState"));
        ObjectNode fields = body.putObject("fields");
        fields.put("TRTYPCD", previous.at("/fields/TRTYPCD").asText());
        fields.put("TRTYDSC", previous.at("/fields/TRTYDSC").asText());
        return body;
    }

    @Test
    @DisplayName("BR-COTRTUPC-020 POST /api/cics/CTTU drives the screen; COMMAREA and programState round-trip as JSON")
    void conversationOverHttp() throws Exception {
        ObjectNode first = json.createObjectNode();
        first.put("aid", "ENTER");
        ObjectNode ca = first.putObject("commarea");
        ca.put("fromTranid", "CA00");
        ca.put("fromProgram", "COADM01C");
        ca.put("userId", "ADMIN001");
        ca.put("userType", "A");
        ca.put("pgmContext", 0);
        JsonNode r1 = send(first);
        assertThat(r1.get("next").asText()).isEqualTo("RETURN_TRANSID");
        assertThat(r1.get("transid").asText()).isEqualTo("CTTU");
        assertThat(r1.at("/fields/INFOMSG").asText()).isEqualTo(CotrtupcTest.SEARCH_INFO);
        assertThat(r1.at("/programState/changeAction").asText()).isEqualTo("\0");
        assertThat(r1.at("/commarea/pgmContext").asInt()).isEqualTo(1);

        ObjectNode enter = next(r1, "ENTER");
        ((ObjectNode) enter.get("fields")).put("TRTYPCD", "1");
        JsonNode r2 = send(enter);
        assertThat(r2.at("/fields/TRTYDSC").asText()).isEqualTo(CotrtupcTest.pad("Purchase", 50));
        assertThat(r2.at("/programState/changeAction").asText()).isEqualTo("S");
        assertThat(r2.at("/programState/oldType").asText()).isEqualTo("01");

        JsonNode r3 = send(next(r2, "PF16"));
        assertThat(r3.at("/programState/changeAction").asText()).isEqualTo("9");
        assertThat(r3.at("/fields/FKEYSA").asText()).isEqualTo("DFHBMDAR");

        JsonNode r4 = send(next(r3, "PF15"));
        assertThat(r4.get("next").asText()).isEqualTo("XCTL");
        assertThat(r4.get("program").asText()).isEqualTo("COADM01C");
        assertThat(r4.at("/commarea/fromProgram").asText()).isEqualTo("COTRTUPC");
    }

    @Test
    @DisplayName("BR-COTRTUPC-021 an abend comes back as next=ABEND with code 9999 and the ABEND-DATA text")
    void abendOverHttp() throws Exception {
        ObjectNode first = json.createObjectNode();
        first.put("aid", "ENTER");
        first.put("firstEntry", true);
        JsonNode r = send(first);
        ObjectNode enter = next(r, "ENTER");
        ((ObjectNode) enter.get("fields")).put("TRTYPCD", "01");
        r = send(enter);
        r = send(next(r, "PF4"));
        r = send(next(r, "PF5"));
        assertThat(r.get("next").asText()).isEqualTo("ABEND");
        assertThat(r.get("abendCode").asText()).isEqualTo("9999");
        assertThat(r.get("plainText").asText()).startsWith("9999COTRTUPC").hasSize(134);
    }
}
