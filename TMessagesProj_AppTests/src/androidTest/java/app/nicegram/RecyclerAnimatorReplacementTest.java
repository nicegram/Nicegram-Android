package app.nicegram;

import androidx.recyclerview.widget.DefaultItemAnimator;
import androidx.recyclerview.widget.RecyclerView;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;

import org.junit.Test;
import org.junit.runner.RunWith;

import java.util.concurrent.FutureTask;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertSame;

@RunWith(AndroidJUnit4.class)
public class RecyclerAnimatorReplacementTest {
    @Test
    public void nestedClearEndsOutgoingAnimatorOnce() throws Exception {
        verifyNestedReplacement(null);
    }

    @Test
    public void nestedReplacementRemainsActive() throws Exception {
        verifyNestedReplacement(new DefaultItemAnimator());
    }

    private void verifyNestedReplacement(RecyclerView.ItemAnimator nested) throws Exception {
        var instrumentation = InstrumentationRegistry.getInstrumentation();
        FutureTask<Void> check = new FutureTask<>(() -> {
            RecyclerView list = new RecyclerView(instrumentation.getTargetContext());
            int[] endings = {0};
            list.setItemAnimator(new DefaultItemAnimator() {
                @Override public void endAnimations() {
                    if (++endings[0] == 1) list.setItemAnimator(nested);
                    super.endAnimations();
                }
            });
            list.setItemAnimator(new DefaultItemAnimator());
            assertSame(nested, list.getItemAnimator());
            assertEquals(1, endings[0]);
            var next = new DefaultItemAnimator();
            list.setItemAnimator(next);
            assertSame(next, list.getItemAnimator());
        }, null);
        instrumentation.runOnMainSync(check);
        check.get();
    }
}
