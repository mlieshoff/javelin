package javelin;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.function.Consumer;
import javafx.animation.Animation;
import javafx.animation.KeyFrame;
import javafx.animation.Timeline;
import javafx.application.Platform;
import javafx.geometry.Pos;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.layout.HBox;
import javafx.util.Duration;

final class CaptureBar extends HBox {
    private static final int LIMIT = 1000;
    private static final int BATCH = 64;
    private final Button toggle = new Button("Start proxy");
    private final Label address = new Label("HTTP only");
    private final Runnable beginSession;
    private final Consumer<List<Exchange>> append;
    private final Timeline updates = new Timeline(new KeyFrame(Duration.millis(100), event -> drain()));
    private final ArrayBlockingQueue<Exchange> incoming = new ArrayBlockingQueue<>(LIMIT);
    private CompletableFuture<LocalProxy> active;
    private int retained;

    CaptureBar(Runnable beginSession, Consumer<List<Exchange>> append) {
        super(12);
        this.beginSession = beginSession;
        this.append = append;
        setAlignment(Pos.CENTER);
        toggle.setId("proxy-toggle");
        address.setId("proxy-address");
        getChildren().addAll(address, toggle);
        updates.setCycleCount(Animation.INDEFINITE);
        toggle.setOnAction(event -> {
            if (active == null) {
                start();
            } else {
                stop();
            }
        });
    }

    private void start() {
        toggle.setDisable(true);
        address.setText("Starting…");
        active = CompletableFuture.supplyAsync(() -> {
            try {
                return new LocalProxy(incoming::offer);
            } catch (InterruptedException interrupted) {
                Thread.currentThread().interrupt();
                throw new CompletionException(interrupted);
            }
        }, Thread::startVirtualThread);
        active.whenCompleteAsync((proxy, error) -> {
            if (active == null) {
                return;
            }
            toggle.setDisable(false);
            if (error != null) {
                active = null;
                address.setText("Proxy unavailable");
                return;
            }
            beginSession.run();
            address.setText("127.0.0.1:" + proxy.port());
            toggle.setText("Stop proxy");
            updates.play();
        }, Platform::runLater);
    }

    private void drain() {
        var batch = new ArrayList<Exchange>();
        incoming.drainTo(batch, Math.min(BATCH, LIMIT - retained));
        if (!batch.isEmpty()) {
            append.accept(batch);
            retained += batch.size();
        }
        if (retained == LIMIT && !toggle.isDisabled()) {
            stop();
        }
    }

    private void stop() {
        toggle.setDisable(true);
        address.setText("Stopping…");
        active.thenAcceptAsync(proxy -> {
            proxy.close();
            try {
                proxy.awaitTermination();
            } catch (InterruptedException interrupted) {
                Thread.currentThread().interrupt();
                throw new CompletionException(interrupted);
            }
        }, Thread::startVirtualThread).whenCompleteAsync((ignored, error) -> {
            updates.stop();
            while (retained < LIMIT && !incoming.isEmpty()) {
                drain();
            }
            incoming.clear();
            active = null;
            boolean full = retained == LIMIT;
            address.setText(error != null ? "Shutdown interrupted" : full ? "Limit reached • restart app" : "HTTP only");
            toggle.setText("Start proxy");
            toggle.setDisable(full || error != null);
        }, Platform::runLater);
    }

    void shutdown() {
        updates.stop();
        if (active != null) {
            active.thenAccept(LocalProxy::close);
            active = null;
        }
    }
}
