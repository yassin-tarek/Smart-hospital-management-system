package com.careflow.util;

import com.careflow.Check;
import com.careflow.TestCase;

import java.time.LocalDate;

/** Form validation and money conversion. Pure logic: no database needed. */
public class ValidatorTest implements TestCase {

    @Override
    public String name() {
        return "Validator and Money";
    }

    @Override
    public void run() {
        phoneNumbers();
        patientForm();
        patientFormBoundaries();
        moneyParsing();
        moneyParsingErrors();
        moneyFormatting();
        validationResult();
    }

    private void phoneNumbers() {
        Check.isTrue(Validator.isPhone("01012345678"), "Egyptian mobile");
        Check.isTrue(Validator.isPhone("+20 101 234 5678"), "International with spaces");
        Check.isTrue(Validator.isPhone("0101-234-5678"), "Dashes are ignored");
        Check.isTrue(Validator.isPhone("1234567"), "7 digits is the shortest allowed");
        Check.isFalse(Validator.isPhone("123456"), "6 digits is too short");
        Check.isTrue(Validator.isPhone("123456789012345"), "15 digits is the longest allowed");
        Check.isFalse(Validator.isPhone("1234567890123456"), "16 digits is too long");
        Check.isFalse(Validator.isPhone("abc"), "Letters");
        Check.isFalse(Validator.isPhone("0101 234 56x8"), "A letter inside a number");
        Check.isFalse(Validator.isPhone(""), "Empty");
        Check.isFalse(Validator.isPhone(null), "null");
    }

    private void patientForm() {
        ValidationResult good = Validator.validatePatient("Mona Hassan", "01012345678",
                "Smouha", LocalDate.of(1992, 3, 14), "Hassan Ali", "01011111111");
        Check.isTrue(good.isValid(), "A complete form is valid");
        Check.equalTo("", good.message(), "No message when valid");

        ValidationResult empty = Validator.validatePatient(
                "", "", "", null, "", "");
        Check.equalTo(6, empty.getErrors().size(), "Every missing field is reported at once");
    }

    private void patientFormBoundaries() {
        LocalDate dob = LocalDate.of(1990, 1, 1);

        Check.isTrue(validWithName("a".repeat(100), dob), "100 characters is the longest name");
        Check.isFalse(validWithName("a".repeat(101), dob), "101 characters is too long");

        Check.isTrue(validWithName("Name", LocalDate.now()), "Born today is valid");
        Check.isFalse(validWithName("Name", LocalDate.now().plusDays(1)), "Born tomorrow is not");
        Check.isTrue(validWithName("Name", LocalDate.of(1900, 1, 1)), "1900-01-01 is the earliest");
        Check.isFalse(validWithName("Name", LocalDate.of(1899, 12, 31)), "Before 1900 is not realistic");
    }

    private boolean validWithName(String name, LocalDate dob) {
        return Validator.validatePatient(name, "01012345678", "Street",
                dob, "Contact", "01011111111").isValid();
    }

    private void moneyParsing() {
        Check.equalTo(50000L, Money.parse("500"), "Whole pounds");
        Check.equalTo(50050L, Money.parse("500.5"), "One decimal");
        Check.equalTo(50050L, Money.parse("500.50"), "Two decimals");
        Check.equalTo(120000L, Money.parse("1,200.00"), "Thousands separator");
        Check.equalTo(7500L, Money.parse("EGP 75"), "Currency prefix");
        Check.equalTo(1230L, Money.parse("  12.30 "), "Spaces around");
        Check.equalTo(0L, Money.parse("0"), "Zero is allowed");
        Check.equalTo(1L, Money.parse("0.01"), "One piaster");
        Check.equalTo(150L, Money.parse("1.500"), "Trailing zeros do not count as decimals");
    }

    private void moneyParsingErrors() {
        for (String bad : new String[]{"", "   ", "abc", "-1", "1.234", "12..5",
                "99999999999999999999"}) {
            Check.expectThrows(IllegalArgumentException.class,
                    () -> Money.parse(bad), "Money.parse must refuse \"" + bad + "\"");
        }
        Check.expectThrows(IllegalArgumentException.class,
                () -> Money.parse(null), "null is refused");
    }

    private void moneyFormatting() {
        Check.equalTo("EGP 500.00", Money.format(50000), "Whole pounds");
        Check.equalTo("EGP 0.00", Money.format(0), "Zero");
        Check.equalTo("EGP 0.01", Money.format(1), "One piaster");
        Check.equalTo("EGP 1,234,567.89", Money.format(123456789), "Grouping");
        Check.equalTo("500.50", Money.plain(50050), "Plain text for an input field");
        Check.equalTo(50050L, Money.parse(Money.plain(50050)), "Round trip");
    }

    private void validationResult() {
        ValidationResult result = new ValidationResult();
        Check.isTrue(result.isValid(), "Starts valid");
        result.add("First problem.");
        result.add("Second problem.");
        Check.isFalse(result.isValid(), "Invalid after an error is added");
        Check.equalTo("First problem.\nSecond problem.", result.message(), "One problem per line");
    }
}
