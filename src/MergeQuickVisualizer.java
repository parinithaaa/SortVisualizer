import javax.swing.*;
import java.awt.*;
import java.awt.event.ActionEvent;
import java.awt.event.ActionListener;
import java.util.Random;
 
public class MergeQuickVisualizer extends JFrame {
 
	// UI
	private final SortPanel sortPanel = new SortPanel();
	private final JComboBox<Algorithm> algorithmCombo = new JComboBox<Algorithm>(Algorithm.values());
	private final JButton shuffleButton = new JButton("Shuffle");
	private final JButton startButton = new JButton("Start");
	private final JButton pauseButton = new JButton("Pause");
	private final JButton stopButton = new JButton("Stop");
	private final JSlider speedSlider = new JSlider(0, 100, 35);
	private final JSpinner sizeSpinner = new JSpinner(new SpinnerNumberModel(120, 10, 500, 5));
 
	// Data
	private int[] values;
	private final Random random = new Random(0);
 
	// Sorting control
	private volatile boolean paused = false;
	private volatile boolean stopped = false;
	private Thread sortingThread;
	private final Object pauseLock = new Object();
 
	// Highlights
	private volatile int compareA = -1;
	private volatile int compareB = -1;
	private volatile int pivotIdx = -1;
 
	// Phase visualization
	private enum Phase { IDLE, MERGE_LEFT, MERGE_RIGHT, MERGING, QUICK_PARTITION, QUICK_RECURSION }
	private volatile Phase phase = Phase.IDLE;
	private volatile int activeLo = -1, activeMid = -1, activeHi = -1;
	private volatile int mergeK = -1;
	private volatile int partitionI = -1, currentJ = -1;
 
	public static void main(String[] args) {
		SwingUtilities.invokeLater(new Runnable() {
			@Override public void run() {
				MergeQuickVisualizer app = new MergeQuickVisualizer();
				app.setVisible(true);
			}
		});
	}
 
	public MergeQuickVisualizer() {
		super("Merge + Quick Sorting Visualizer");
		setDefaultCloseOperation(WindowConstants.EXIT_ON_CLOSE);
		setLayout(new BorderLayout());
		setSize(1000, 650);
		setLocationRelativeTo(null);
 
		values = makeRandomArray(((Integer) sizeSpinner.getValue()).intValue());
		sortPanel.setPreferredSize(new Dimension(1000, 520));
		add(sortPanel, BorderLayout.CENTER);
 
		JPanel controls = new JPanel(new GridBagLayout());
		GridBagConstraints c = new GridBagConstraints();
		c.insets = new Insets(6, 6, 6, 6);
		c.gridy = 0;
 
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
 
		shuffleButton.addActionListener(new ActionListener() {
			@Override public void actionPerformed(ActionEvent e) { onShuffle(e); }
		});
		startButton.addActionListener(new ActionListener() {
			@Override public void actionPerformed(ActionEvent e) { onStart(e); }
		});
		pauseButton.addActionListener(new ActionListener() {
			@Override public void actionPerformed(ActionEvent e) { onPauseResume(e); }
		});
		stopButton.addActionListener(new ActionListener() {
			@Override public void actionPerformed(ActionEvent e) { onStop(e); }
		});
 
		updateButtonsIdle();
	}
 
	private void onShuffle(ActionEvent e) {
		if (isSorting()) return;
		values = makeRandomArray(((Integer) sizeSpinner.getValue()).intValue());
		clearHighlights();
		sortPanel.repaint();
	}
 
	private void onStart(ActionEvent e) {
		if (isSorting()) return;
		clearHighlights();
		paused = false;
		stopped = false;
		disableDuringSort();
		sortingThread = new Thread(new Runnable() {
			@Override public void run() {
				try {
					Algorithm selected = (Algorithm) algorithmCombo.getSelectedItem();
					if (selected != null) {
						switch (selected) {
							case MERGE:
								mergeSort(values);
								break;
							case QUICK:
								quickSort(values);
								break;
							default:
								throw new IllegalArgumentException("Unknown algorithm: " + selected);
						}
					}
				} finally {
					SwingUtilities.invokeLater(new Runnable() {
						@Override public void run() { updateButtonsIdle(); }
					});
					clearHighlights();
					sortPanel.repaint();
				}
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
 
	private int[] makeRandomArray(int n) {
		int[] arr = new int[n];
		for (int i = 0; i < n; i++) arr[i] = i + 1;
		for (int i = n - 1; i > 0; i--) {
			int j = random.nextInt(i + 1);
			swap(arr, i, j);
		}
		return arr;
	}
 
	// Panel
 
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
				int y = height - barHeight;
 
				Color color = colorForIndex(i);
 
				g2.setColor(color);
				g2.fillRect(x, y, (int) Math.ceil(barWidth), barHeight);
			}
 
			g2.dispose();
		}
	}
 
	// Coloring
 
	private Color colorForIndex(int i) {
		if (i == compareA || i == compareB) return new Color(255, 99, 71);
		if (i == pivotIdx) return new Color(255, 165, 0);
 
		if (phase == Phase.MERGE_LEFT || phase == Phase.MERGE_RIGHT || phase == Phase.MERGING) {
			boolean inLeft  = activeLo != -1 && i >= activeLo && i <= activeMid;
			boolean inRight = activeHi != -1 && i >  activeMid && i <= activeHi;
			boolean merged  = mergeK != -1 && i >= activeLo && i < mergeK;
 
			if (merged)  return new Color(60, 179, 113);
			if (inLeft)  return new Color(65, 105, 225);
			if (inRight) return new Color(147, 112, 219);
		}
 
		if (phase == Phase.QUICK_PARTITION || phase == Phase.QUICK_RECURSION) {
			boolean inSeg = activeLo != -1 && i >= activeLo && i <= activeHi;
			if (inSeg) {
				if (i == partitionI) return new Color(72, 209, 204);
				if (i == currentJ)   return new Color(220, 20, 60);
				return new Color(180, 180, 180);
			}
		}
 
		return new Color(180, 180, 180);
	}
 
	// Timing
 
	private int currentDelayMs() {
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
				Thread.sleep(Math.min(remaining, 16));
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
 
	// Merge sort
 
	private void mergeSort(int[] a) {
		int[] aux = a.clone();
		mergeSortRec(a, aux, 0, a.length - 1);
		clearHighlights();
		step();
	}
 
	private void mergeSortRec(int[] a, int[] aux, int lo, int hi) {
		if (stopped) throw new StopRequested();
		if (lo >= hi) return;
 
		int mid = lo + (hi - lo) / 2;
 
		phase = Phase.MERGE_LEFT;  activeLo = lo; activeMid = mid; activeHi = hi; mergeK = -1;
		step();
		mergeSortRec(a, aux, lo, mid);
 
		phase = Phase.MERGE_RIGHT; activeLo = lo; activeMid = mid; activeHi = hi; mergeK = -1;
		step();
		mergeSortRec(a, aux, mid + 1, hi);
 
		phase = Phase.MERGING;     activeLo = lo; activeMid = mid; activeHi = hi; mergeK = lo;
		step();
		merge(a, aux, lo, mid, hi);
		phase = Phase.IDLE; activeLo = activeMid = activeHi = mergeK = -1;
		step();
	}
 
	private void merge(int[] a, int[] aux, int lo, int mid, int hi) {
		System.arraycopy(a, lo, aux, lo, hi - lo + 1);
		int i = lo, j = mid + 1, k = lo;
		while (i <= mid || j <= hi) {
			if (j > hi || (i <= mid && aux[i] <= aux[j])) {
				a[k] = aux[i++];
			} else {
				a[k] = aux[j++];
			}
			mergeK = k + 1;
			step();
			k++;
		}
	}
 
	// Quick sort
 
 
	private void quickSort(int[] a) {
		quickSortRec(a, 0, a.length - 1);
		clearHighlights();
		step();
	}
 
	private void quickSortRec(int[] a, int lo, int hi) {
		if (stopped) throw new StopRequested();
		if (lo >= hi) return;
 
		phase = Phase.QUICK_RECURSION; activeLo = lo; activeHi = hi; activeMid = -1;
		step();
 
		int p = partitionLomuto(a, lo, hi);
 
		quickSortRec(a, lo, p - 1);
		quickSortRec(a, p + 1, hi);
	}
 
	private int partitionLomuto(int[] a, int lo, int hi) {
		int pivot = a[hi];
		int i = lo;
		phase = Phase.QUICK_PARTITION; activeLo = lo; activeHi = hi; activeMid = -1;
		highlightPivot(hi); partitionI = i; currentJ = -1;
		step();
 
		for (int j = lo; j < hi; j++) {
			currentJ = j;
			step();
			if (a[j] < pivot) {
				swap(a, j, i);
				partitionI = i + 1;
				step();
				i++;
			}
		}
		swap(a, i, hi);
		step();
 
		highlightPivot(-1);
		currentJ = -1; partitionI = -1;
		return i;
	}
 
	// Utils
 
	private void highlightPivot(int idx) { pivotIdx = idx; }
	private void clearHighlights() {
		compareA = -1; compareB = -1; pivotIdx = -1;
		activeLo = activeMid = activeHi = -1;
		mergeK = -1;
		partitionI = -1; currentJ = -1;
		phase = Phase.IDLE;
	}
 
	private void swap(int[] a, int i, int j) {
		int tmp = a[i];
		a[i] = a[j];
		a[j] = tmp;
	}
 
	enum Algorithm {
		MERGE("Merge Sort"),
		QUICK("Quick Sort");
 
		private final String label;
		Algorithm(String label) { this.label = label; }
		@Override public String toString() { return label; }
	}
}
 