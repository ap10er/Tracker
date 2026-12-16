package com.ap10er.tracker.service;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class CartTelegramBotTest {

    @Test
    void escapesHtmlSpecialCharacters() {
        assertThat(CartTelegramBot.escape("A & B < C > D")).isEqualTo("A &amp; B &lt; C &gt; D");
    }

    @Test
    void nullNameBecomesPlaceholder() {
        assertThat(CartTelegramBot.escape(null)).isEqualTo("(без названия)");
    }

    @Test
    void leavesPlainTextUntouched() {
        assertThat(CartTelegramBot.escape("Футболка хлопок")).isEqualTo("Футболка хлопок");
    }
}
