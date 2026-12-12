import org.junit.runner.JUnitCore;
import org.junit.runner.Result;
import org.junit.runner.Description;
import org.junit.runner.notification.Failure;
import org.junit.runner.notification.RunListener;

public final class TestLog extends RunListener {
    private boolean failed;
    @Override public void testStarted(Description description) {failed=false;}
    @Override public void testFailure(Failure failure) {failed=true;System.out.println(failure.getTrace());}
    @Override public void testFinished(Description description) {
        System.out.println((failed ? "FAIL " : "PASS ") + description.getClassName()+"."+description.getMethodName());
    }
    public static void main(String[] args) throws Exception {
        JUnitCore runner = new JUnitCore();
        runner.addListener(new TestLog());
        Class<?>[] classes = new Class<?>[args.length];
        for (int i=0; i<args.length; i++) classes[i] = Class.forName(args[i]);
        Result result = runner.run(classes);
        System.out.println("Ran " + result.getRunCount() + " tests, failures " + result.getFailureCount()
                + ", ignored " + result.getIgnoreCount() + ", " + result.getRunTime() + " ms");
        if (!result.wasSuccessful()) System.exit(1);
    }
}
