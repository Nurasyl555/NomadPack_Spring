package kz.nomadpack.gear.messaging;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import static org.mockito.Mockito.*;

class PackedGearTest {
    @Test
    void rejectionLeavesStockUntouched() throws Exception {
        var db = mock(JdbcTemplate.class);
        new PackedGearListener(new ObjectMapper(), db).consume("{\"eventType\":\"RENTAL_REJECTED\"}");
        verifyNoInteractions(db);
    }
}
