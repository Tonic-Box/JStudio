package com.tonic.ui.core.component;

import com.tonic.ui.core.SwingWorkers;
import com.tonic.ui.theme.JStudioTheme;
import com.tonic.util.Failures;

import javax.swing.JButton;
import javax.swing.JComponent;
import javax.swing.JPanel;
import javax.swing.OverlayLayout;
import javax.swing.Timer;
import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.FontMetrics;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.geom.Arc2D;
import java.util.function.Consumer;

/** Loads what a view shows, off the event thread, and covers the view meanwhile: with a spinner and a way to cancel, or with the reason when there is nothing to show. */
public class LoadingOverlay extends JPanel
{

    private static final int SPINNER_SIZE = 32;
    private static final int SPINNER_THICKNESS = 3;
    private static final int ARC_ANGLE = 270;
    private static final int ANIMATION_DELAY = 40;
    private static final int SPINNER_DELAY = 150;
    private static final int CANCEL_DELAY = 1_000;
    private static final int BUTTON_GAP = 60;
    private static final int MARGIN = 12;

    private final Timer animationTimer = new Timer(ANIMATION_DELAY, e -> animate());
    private final Timer spinnerTimer = new Timer(SPINNER_DELAY, e -> setVisible(true));
    private final Timer cancelTimer = new Timer(CANCEL_DELAY, e -> offer("Cancel", this::stop));
    private final JButton button = new JButton();

    private String message = "";
    private int rotation = 0;
    private Load current;
    private Runnable retry;
    private Runnable buttonAction;

    /** Creates the overlay, which is hidden until something is loaded. */
    public LoadingOverlay()
    {
        setLayout(null);
        setOpaque(false);
        setVisible(false);
        spinnerTimer.setRepeats(false);
        cancelTimer.setRepeats(false);
        button.setVisible(false);
        button.addActionListener(e -> buttonAction.run());
        add(button);
    }

    /**
     * Puts the overlay over what it covers.
     *
     * @param content what is covered while it loads
     * @return the panel with both
     */
    public JPanel over(JComponent content)
    {
        JPanel layers = new JPanel();
        layers.setLayout(new OverlayLayout(layers));
        setAlignmentX(0.5f);
        setAlignmentY(0.5f);
        content.setAlignmentX(0.5f);
        content.setAlignmentY(0.5f);
        layers.add(this);
        layers.add(content);
        return layers;
    }

    private void animate()
    {
        rotation = (rotation + 10) % 360;
        repaint();
    }

    /**
     * Starts to load, in place of what is being loaded. The user can cancel it, and try again after that or after a failure.
     *
     * @param <T> the type of what is loaded
     * @param message what is shown meanwhile
     * @param work gets what the view shows, off the event thread
     * @param show receives it on the event thread, unless the load was cancelled
     */
    public <T> void load(String message, Load.Work<T> work, Consumer<T> show)
    {
        load(message, work, show, false);
    }

    private <T> void load(String message, Load.Work<T> work, Consumer<T> show, boolean again)
    {
        cancel();
        Load load = new Load(again);
        current = load;
        retry = () -> load(message, work, show, true);
        this.message = message;
        rotation = 0;
        animationTimer.start();
        spinnerTimer.restart();
        cancelTimer.restart();
        SwingWorkers.run(() -> work.run(load), result ->
        {
            if (!load.isCancelled())
            {
                cancel();
                show.accept(result);
            }
        }, failure ->
        {
            if (!load.isCancelled())
            {
                endWith(Failures.describe(failure));
            }
        });
    }

    private void stop()
    {
        endWith("Cancelled");
    }

    private void endWith(String reason)
    {
        Runnable next = retry;
        cancel();
        retry = next;
        message = reason;
        setVisible(true);
        offer("Try Again", next);
    }

    private void offer(String label, Runnable action)
    {
        buttonAction = action;
        button.setText(label);
        button.setSize(button.getPreferredSize());
        button.setVisible(true);
        revalidate();
        repaint();
    }

    /** Stops loading, if it is, and uncovers the view. */
    public void cancel()
    {
        if (current != null)
        {
            current.cancel();
        }
        current = null;
        retry = null;
        animationTimer.stop();
        spinnerTimer.stop();
        cancelTimer.stop();
        button.setVisible(false);
        setVisible(false);
    }

    /**
     * Tells whether the view has nothing to show yet, or cannot have it.
     *
     * @return true while it is being loaded, and after that was cancelled or failed
     */
    public boolean isBusy()
    {
        return retry != null;
    }

    /**
     * Tells whether the view is being loaded.
     *
     * @return true while it is
     */
    public boolean isLoading()
    {
        return current != null;
    }

    @Override
    public void doLayout()
    {
        button.setLocation((getWidth() - button.getWidth()) / 2, getHeight() / 2 + BUTTON_GAP);
    }

    @Override
    protected void paintComponent(Graphics g)
    {
        super.paintComponent(g);
        Graphics2D g2 = (Graphics2D) g.create();
        g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g2.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);

        int width = getWidth();
        int height = getHeight();

        Color bgColor = JStudioTheme.getBgPrimary();
        Color overlayColor = new Color(bgColor.getRed(), bgColor.getGreen(), bgColor.getBlue(), 200);
        g2.setColor(overlayColor);
        g2.fillRect(0, 0, width, height);

        int centerX = width / 2;
        int centerY = height / 2;

        if (isLoading())
        {
            paintSpinner(g2, centerX, centerY);
        }

        g2.setColor(JStudioTheme.getTextPrimary());
        g2.setFont(JStudioTheme.getUIFont(13));
        FontMetrics fm = g2.getFontMetrics();
        String progress = isLoading() ? current.getMessage() : null;
        String text = fitted(progress == null ? message : progress, fm, width - 2 * MARGIN);
        g2.drawString(text, centerX - fm.stringWidth(text) / 2, centerY + SPINNER_SIZE / 2 + 10);

        g2.dispose();
    }

    private void paintSpinner(Graphics2D g2, int centerX, int centerY)
    {
        Color trackColor = JStudioTheme.getBorder();
        g2.setColor(trackColor);
        g2.setStroke(new BasicStroke(SPINNER_THICKNESS, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        g2.drawOval(centerX - SPINNER_SIZE / 2, centerY - SPINNER_SIZE / 2 - 15, SPINNER_SIZE, SPINNER_SIZE);

        Color spinnerColor = JStudioTheme.getAccent();
        g2.setColor(spinnerColor);
        g2.setStroke(new BasicStroke(SPINNER_THICKNESS, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));

        Arc2D arc = new Arc2D.Double(centerX - SPINNER_SIZE / 2.0, centerY - SPINNER_SIZE / 2.0 - 15, SPINNER_SIZE, SPINNER_SIZE, rotation, ARC_ANGLE, Arc2D.OPEN);
        g2.draw(arc);
    }

    private static String fitted(String text, FontMetrics metrics, int width)
    {
        if (metrics.stringWidth(text) <= width)
        {
            return text;
        }
        int end = 0;
        int used = metrics.stringWidth("...");
        while (end < text.length() && used + metrics.charWidth(text.charAt(end)) <= width)
        {
            used += metrics.charWidth(text.charAt(end));
            end++;
        }
        return text.substring(0, end) + "...";
    }

    @Override
    public void addNotify()
    {
        super.addNotify();
        if (isLoading())
        {
            animationTimer.start();
        }
    }

    @Override
    public void removeNotify()
    {
        super.removeNotify();
        animationTimer.stop();
    }
}
