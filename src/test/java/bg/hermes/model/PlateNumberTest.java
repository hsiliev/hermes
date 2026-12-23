package bg.hermes.model;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class PlateNumberTest {

    @Test
    void dropsSpacesAndDashesAndUpperCases() {
        assertThat(PlateNumber.parse(" cb 0001-tt ")).contains(new PlateNumber("CB0001TT"));
    }

    @Test
    void turnsCyrillicLookalikesIntoLatinLetters() {
        // the plate letters that exist in both alphabets: А В Е К М Н О Р С Т У Х
        assertThat(PlateNumber.parse("СВ0001ТТ")).contains(new PlateNumber("CB0001TT"));
        assertThat(PlateNumber.parse("АВЕКМНОРСТУХ")).contains(new PlateNumber("ABEKMHOPCTYX"));
    }

    @Test
    void blankInputIsNoPlate() {
        assertThat(PlateNumber.parse(null)).isEmpty();
        assertThat(PlateNumber.parse("")).isEmpty();
        assertThat(PlateNumber.parse(" - ")).isEmpty();
    }

    @Test
    void rejectsCharactersThatAreNotPartOfAPlate() {
        assertThatThrownBy(() -> PlateNumber.parse("CB73#4TT"))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("CB73#4TT");
        assertThatThrownBy(() -> PlateNumber.parse("ЖЖ1234ЖЖ"))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void rejectsImplausiblyLongInput() {
        assertThatThrownBy(() -> PlateNumber.parse("A".repeat(13)))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
