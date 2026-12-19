package com.careflow;
import com.careflow.database.TransactionManagerTest;
import com.careflow.service.AppointmentServiceTest;
import com.careflow.service.ConcurrencyTest;
import com.careflow.service.ConsultationFacadeTest;
import com.careflow.service.DoctorScheduleTest;
import com.careflow.service.PharmacyBillingServiceTest;
import com.careflow.service.ReportServiceTest;
import com.careflow.service.UserServiceTest;
import com.careflow.util.ValidatorTest;
import com.careflow.state.AppointmentStateTest;
import java.util.List;

/**
 * Runs every test and prints the result.
 *
 * Run it with:
 *   mvn test-compile exec:java "-Dexec.mainClass=com.careflow.TestRunner" "-Dexec.classpathScope=test"
 *
 * On failure it throws instead of calling System.exit,
 * because System.exit would also stop Maven.
 */
public class TestRunner {

    // Add each new test class to this list.
private static final List<TestCase> TESTS = List.of(
        new PasswordHasherTest(),
        new RoleNavigationTest(),
        new AuthServiceTest(),
        new AppointmentStateTest(),
        new DoctorScheduleTest(),
        new TransactionManagerTest(),
        new AppointmentServiceTest(),
        new UserServiceTest(),
        new ValidatorTest(),
        new ConsultationFacadeTest(),
        new PharmacyBillingServiceTest(),
        new ConcurrencyTest(),
        new ReportServiceTest()
);

    public static void main(String[] args) {

        int failed = 0;

        for (TestCase test : TESTS) {
            try {
                test.run();
                System.out.println("PASS  " + test.name());
            } catch (Throwable error) {
                failed++;
                System.out.println("FAIL  " + test.name());
                System.out.println("      " + error);
            }
        }

        System.out.println();
        System.out.println((TESTS.size() - failed) + " passed, "
                + failed + " failed");

        if (failed > 0) {
            throw new AssertionError(failed + " test(s) failed.");
        }
    }
}
