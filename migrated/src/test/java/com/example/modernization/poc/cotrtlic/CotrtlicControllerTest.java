package com.example.modernization.poc.cotrtlic;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.http.converter.json.Jackson2ObjectMapperBuilder;
import org.springframework.http.converter.json.MappingJackson2HttpMessageConverter;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

class CotrtlicControllerTest {

    private final ObjectMapper json = Jackson2ObjectMapperBuilder.json().build();
    private final InMemoryCotrtlicRepository repo = InMemoryCotrtlicRepository.numbered(16);
    private final MockMvc mvc = MockMvcBuilders
            .standaloneSetup(new CotrtlicController(new Cotrtlic(repo, CotrtlicTest.CLOCK, new CotrtlicDsntiac())))
            .setMessageConverters(new MappingJackson2HttpMessageConverter(json))
            .build();

    private JsonNode exchange(String body) throws Exception {
        String out = mvc.perform(post("/api/cics/CTLI").contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.next").exists())
                .andReturn().getResponse().getContentAsString();
        return json.readTree(out);
    }

    private String next(JsonNode previous, String aid) {
        ObjectNode req = json.createObjectNode();
        req.put("aid", aid);
        req.set("fields", json.createObjectNode());
        req.set("commarea", previous.get("commarea"));
        req.set("programState", previous.get("programState"));
        req.put("firstEntry", false);
        return req.toString();
    }

    @Test
    @DisplayName("BR-COTRTLIC-040 BR-COTRTLIC-001 POST /api/cics/CTLI drives the screen and round-trips programState")
    void driveOverHttp() throws Exception {
        JsonNode first = exchange("{\"aid\":\"ENTER\",\"firstEntry\":true}");
        assertThat(first.get("next").asText()).isEqualTo("RETURN_TRANSID");
        assertThat(first.get("transid").asText()).isEqualTo("CTLI");
        assertThat(first.at("/fields/TRTTYP1").asText()).isEqualTo("01");
        assertThat(first.at("/fields/PAGENO").asText()).isEqualTo("1  ");
        assertThat(first.at("/commarea/userType").asText()).isEqualTo("A");
        assertThat(first.at("/programState/nextPageInd").asText()).isEqualTo("Y");

        JsonNode second = exchange(next(first, "PF20"));
        assertThat(second.at("/fields/PAGENO").asText()).isEqualTo("2  ");
        assertThat(second.at("/fields/TRTTYP1").asText()).isEqualTo("08");

        JsonNode third = exchange(next(second, "PF8"));
        assertThat(third.at("/programState/nextPageInd").asText()).isEqualTo("\u0000");
        JsonNode fourth = exchange(next(third, "PF7"));
        assertThat(fourth.at("/fields/TRTTYP1").asText()).isEqualTo("08");

        JsonNode exit = exchange(next(fourth, "PF15"));
        assertThat(exit.get("next").asText()).isEqualTo("XCTL");
        assertThat(exit.get("program").asText()).isEqualTo("COADM01C");
        assertThat(exit.at("/commarea/toTranid").asText()).isEqualTo("CA00");
    }

    @Test
    @DisplayName("BR-COTRTLIC-040 programState with LOW-VALUES survives JSON serialisation")
    void stateRoundTrip() throws Exception {
        CotrtlicState s = CotrtlicState.initialized();
        s.rowCode[3] = "\u0000\u0000";
        s.nextPageInd = "\u0000";
        s.screenNum = 4;
        CotrtlicState back = json.readValue(json.writeValueAsString(s), CotrtlicState.class);
        assertThat(back).usingRecursiveComparison().isEqualTo(s);
    }
}
