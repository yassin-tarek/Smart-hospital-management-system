package com.careflow;

/** One test. TestRunner runs every TestCase it knows about. */
public interface TestCase {

    /** Short name printed in the results. */
    String name();

    /** Runs the test. Throw an exception (usually from Check) to fail. */
    void run() throws Exception;
}
