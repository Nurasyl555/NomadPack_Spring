package kz.nomadpack.gear;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(GearController.class)
class GearControllerTest {
    @Autowired MockMvc mvc;
    @MockitoBean GearService service;

    @Test
    void reversedPriceRangeReturnsBadRequest() throws Exception {
        mvc.perform(get("/api/v1/gear?minPrice=2&maxPrice=1").with(user("hiker")))
                .andExpect(status().isBadRequest());
    }
}
