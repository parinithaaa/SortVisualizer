import javax.swing.*;
import java.awt.*;
import java.awt.event.ActionEvent;
import java.util.Random;
 
public class SortingVisualizer extends JFrame {
 
	public static void main(String[] args) {
		SwingUtilities.invokeLater(() -> {
			SortingVisualizer app = new SortingVisualizer();
			app.setVisible(true);
		});
	}
	
	private final SortPanel sortPanel = new SortPanel();
	private final JComboBox<Algorithm> algorithmCombo = new JComboBox<>(Algorithm.values());
	private final JSpinner sizeSpinner = new JSpinner(new SpinnerNumberModel(50, 10, 500, 10));
	private final JSlider speedSlider = new JSlider(0, 100, 50);
	private final JButton shuffleButton = new JButton("Shuffle");
	private final JButton startButton = new JButton("Start");
	private final JButton pauseButton = new JButton("Pause");
	private final JButton stopButton = new JButton("Stop");
	
 
	private int[] values;
	private final Random random = new Random(0);
 
	private volatile boolean paused = false;
	private volatile boolean stopped = false;
	private Thread sortingThread;
	private final Object pauseLock = new Object();
 
	private volatile int compareA = -1;
	private volatile int compareB = -1;
	private volatile int pivotIdx = -1; // unused now but harmless
 
	private volatile int idxI = -1;
	private volatile int idxJ = -1;
 

 
	public SortingVisualizer() {
		super("Sorting Visualizer — Bubble, Selection, Insertion");
		setDefaultCloseOperation(WindowConstants.EXIT_ON_CLOSE);
		setLayout(new BorderLayout());
		setSize(1000, 650);
		setLocationRelativeTo(null);
 
		values = makeRandomArray((Integer) sizeSpinner.getValue());
		sortPanel.setPreferredSize(new Dimension(1000, 520));
		add(sortPanel, BorderLayout.CENTER);
 
		JPanel controls = new JPanel(new GridBagLayout());
		GridBagConstraints c = new GridBagConstraints();
		c.insets = new Insets(4, 4, 4, 4);
		c.gridx = 0;
		c.gridx = 0; controls.add(new JLabel("Algorithm:"), c);
		c.gridx = 1; controls.add(algorithmCombo, c);
		c.gridx = 2; controls.add(new JLabel("Size:"), c);
		c.gridx = 3; controls.add(sizeSpinner, c);
		c.gridx = 4; controls.add(new JLabel("Speed:"), c);
		speedSlider.setMajorTickSpacing(20);
		speedSlider.setPaintTicks(true);
		c.gridx = 5; controls.add(speedSlider, c);
		c.gridx = 6; controls.add(shuffleButton, c);
		c.gridx = 7; controls.add(startButton, c);
		c.gridx = 8; controls.add(pauseButton, c);
		c.gridx = 9; controls.add(stopButton, c);
 
		add(controls, BorderLayout.NORTH);
 
		shuffleButton.addActionListener(this::onShuffle);
		startButton.addActionListener(this::onStart);
		pauseButton.addActionListener(this::onPauseResume);
		stopButton.addActionListener(this::onStop);
 
		updateButtonsIdle();
	}
 
	private int[] makeRandomArray(int n) {
		int[] arr = new int[n];
		for (int i = 0; i < n; i++) arr[i] = i + 1;
		for (int i = n - 1; i > 0; i--) {
			int j = random.nextInt(i + 1);
			swap(arr, i, j);
		}
		return arr;
	}
	
	private void onShuffle(ActionEvent e) {
//		if (isSorting()) return;
		values = makeRandomArray((Integer) sizeSpinner.getValue());
		clearHighlights();
		sortPanel.repaint();
	}
 
	private void clearHighlights() {
		compareA = -1;
		compareB = -1;
		pivotIdx = -1;
		idxI = -1;
		idxJ = -1;
	}
	
	private void onStart(ActionEvent e) {
		if (isSorting()) return;
		clearHighlights();
		paused = false;
		stopped = false;
		disableDuringSort();
		sortingThread = new Thread(() -> {
			try {
				Algorithm selected = (Algorithm) algorithmCombo.getSelectedItem();
				if (selected != null) {
					switch (selected) {
						case BUBBLE:
							bubbleSort(values);
							break;
						case SELECTION:
							selectionSort(values);
							break;
						case INSERTION:
							insertionSort(values);
							break;
						default:
							throw new IllegalArgumentException("Unknown algorithm: " + selected);
					}
				}
			} finally {
				SwingUtilities.invokeLater(this::updateButtonsIdle);
				clearHighlights();
				sortPanel.repaint();
			}
		}, "sorting-thread");
		sortingThread.start();
	}
 
	private void onPauseResume(ActionEvent e) {
		if (!isSorting()) return;
		if (!paused) {
			paused = true;
			pauseButton.setText("Resume");
		} else {
			synchronized (pauseLock) {
				paused = false;
				pauseLock.notifyAll();
			}
			pauseButton.setText("Pause");
		}
	}
 
	private void onStop(ActionEvent e) {
		if (!isSorting()) return;
		stopped = true;
		synchronized (pauseLock) {
			paused = false;
			pauseLock.notifyAll();
		}
	}
 
	private boolean isSorting() {
		return sortingThread != null && sortingThread.isAlive();
	}
 
	private void disableDuringSort() {
		shuffleButton.setEnabled(false);
		startButton.setEnabled(false);
		pauseButton.setEnabled(true);
		stopButton.setEnabled(true);
		sizeSpinner.setEnabled(false);
		algorithmCombo.setEnabled(false);
	}
 
	private void updateButtonsIdle() {
		shuffleButton.setEnabled(true);
		startButton.setEnabled(true);
		pauseButton.setEnabled(false);
		stopButton.setEnabled(false);
		sizeSpinner.setEnabled(true);
		algorithmCombo.setEnabled(true);
		pauseButton.setText("Pause");
	}
 
 
	private class SortPanel extends JPanel {
		@Override
		protected void paintComponent(Graphics g) {
			super.paintComponent(g);
			Graphics2D g2 = (Graphics2D) g.create();
			g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_OFF);
 
			int width = getWidth();
			int height = getHeight();
			g2.setColor(new Color(30, 30, 30));
			g2.fillRect(0, 0, width, height);
 
			if (values == null || values.length == 0) {
				g2.dispose();
				return;
			}
 
			int n = values.length;
			double barWidth = Math.max(1.0, (double) width / n);
			int max = n;
 
			for (int i = 0; i < n; i++) {
				int val = values[i];
				int barHeight = (int) Math.round(((double) val / max) * (height - 20));
				int x = (int) Math.round(i * barWidth);
				int w = (int) Math.ceil(barWidth);
				int y = height - barHeight;
 
				Color color = new Color(180, 180, 180);
				if (i == compareA || i == compareB) color = new Color(255, 99, 71); // tomato
				if (i == pivotIdx) color = new Color(255, 165, 0); // unused now
 
				g2.setColor(color);
				g2.fillRect(x, y, w, barHeight);
 
				// value label on/near the bar
				String s = String.valueOf(val);
				FontMetrics fm = g2.getFontMetrics();
				int textW = fm.stringWidth(s);
				int textX = x + Math.max(0, (w - textW) / 2);
				boolean enoughSpace = barHeight >= (fm.getAscent() + 4) && w >= 12;
				if (enoughSpace) {
					g2.setColor(Color.BLACK);
					int textY = y + Math.min(barHeight - 2, fm.getAscent() + 2);
					g2.drawString(s, textX, textY);
				} else {
					g2.setColor(new Color(200, 200, 200));
					int textY = Math.max(14, y - 3);
					g2.drawString(s, textX, textY);
				}
 
				// i/j markers
				if (i == idxI) {
					g2.setColor(new Color(72, 209, 204)); // cyan for i
					g2.drawString("i", x + 2, Math.max(12, y - 10));
				}
				if (i == idxJ) {
					g2.setColor(new Color(255, 215, 0)); // gold for j
					int yJ = (i == idxI) ? Math.max(12, y - 22) : Math.max(12, y - 10);
					g2.drawString("j", x + 2, yJ);
				}
			}
 
			// Top-left overlay of current indices
			g2.setColor(new Color(200, 200, 200));
			g2.drawString("i=" + (idxI >= 0 ? idxI : "-") + "  j=" + (idxJ >= 0 ? idxJ : "-"), 8, 16);
 
			g2.dispose();
		}
	}
 
	// Visualization helpers
	private void highlightCompare(int a, int b) {
		compareA = a;
		compareB = b;
	}
 
	
 
	private int currentDelayMs() {
		// Map [0..100] -> approximately [80ms..2000ms]
		int s = speedSlider.getValue();
		int fast = 80;
		int slow = 2000;
		return slow - (int) ((slow - fast) * (s / 100.0));
	}
 
	private void step() {
		if (stopped) throw new StopRequested();
		sortPanel.repaint();
		try {
			int sleep = currentDelayMs();
			int remaining = sleep;
			while (remaining > 0) {
				long before = System.currentTimeMillis();
				Thread.sleep(Math.min(remaining, 300));
				if (stopped) throw new StopRequested();
				synchronized (pauseLock) {
					while (paused && !stopped) pauseLock.wait();
				}
				long after = System.currentTimeMillis();
				remaining -= (int) Math.max(0, after - before);
			}
		} catch (InterruptedException ignored) {
		}
	}
 
	private static class StopRequested extends RuntimeException {}
 
 
	private void bubbleSort(int[] a) {
		int n = a.length;
		for (int i = 0; i < n - 1; i++) {
			idxI = i; step();
			for (int j = 0; j < n - i - 1; j++) {
				idxJ = j;
				highlightCompare(j, j + 1);
				step();
				if (a[j] > a[j + 1]) {
					swap(a, j, j + 1);
					step();
				}
			}
		}
		clearHighlights();
		step();
	}
 
	private void selectionSort(int[] a) {
		int n = a.length;
		for (int i = 0; i < n - 1; i++) {
			idxI = i; step();
			int minIdx = i;
			for (int j = i + 1; j < n; j++) {
				idxJ = j;
				highlightCompare(minIdx, j);
				step();
				if (a[j] < a[minIdx]) {
					minIdx = j;
					highlightCompare(minIdx, j);
					step();
				}
			}
			if (minIdx != i) {
				swap(a, i, minIdx);
				step();
			}
		}
		clearHighlights();
		step();
	}
 
	private void insertionSort(int[] a) {
		for (int i = 1; i < a.length; i++) {
			idxI = i; step();
			int key = a[i];
			int j = i - 1;
			while (j >= 0 && a[j] > key) {
				idxJ = j;
				highlightCompare(j, j + 1);
				step();
				a[j + 1] = a[j];
				j--;
				step();
			}
			a[j + 1] = key;
			step();
		}
		clearHighlights();
		step();
	}
 
	private void swap(int[] a, int i, int j) {
		int tmp = a[i];
		a[i] = a[j];
		a[j] = tmp;
	}
 
	enum Algorithm {
		BUBBLE("Bubble Sort"),
		SELECTION("Selection Sort"),
		INSERTION("Insertion Sort");
 
		private final String label;
		Algorithm(String label) { this.label = label; }
		@Override public String toString() { return label; }
	}
}