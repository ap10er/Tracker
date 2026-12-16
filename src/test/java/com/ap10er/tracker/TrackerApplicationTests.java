package com.ap10er.tracker;

import com.ap10er.tracker.repository.CartItemRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:tracker;MODE=PostgreSQL;DB_CLOSE_DELAY=-1",
        "spring.datasource.driver-class-name=org.h2.Driver",
        "spring.datasource.username=sa",
        "spring.datasource.password=",
        "spring.jpa.properties.hibernate.dialect=org.hibernate.dialect.H2Dialect",
        "spring.jpa.hibernate.ddl-auto=create-drop",
        "spring.flyway.enabled=false",
        "tracker.runners.enabled=false",
        "telegram.bot-token=test-token",
        "telegram.chat-id="
})
class TrackerApplicationTests {

    @Autowired
    private CartItemRepository repository;

    @Test
    void contextLoads() {
        assertThat(repository.count()).isZero();
    }
}
