import pandas as pd
import matplotlib.pyplot as plt
import seaborn as sns
from scipy import stats
import numpy as np

# Read the CSV file
df = pd.read_csv('results.csv')

# Display basic statistics
print("=== Descriptive Statistics (in ms) ===")
print(df.describe())
print("\n")

# Create boxplot
plt.figure(figsize=(12, 6))
df.boxplot(grid=False)
plt.ylabel('Time (ms)')
plt.title('Performance Comparison: Execution Time Distribution')
plt.xticks(rotation=45, ha='right')
plt.tight_layout()
plt.savefig('boxplot.png', dpi=300, bbox_inches='tight')

df_no_seq = df.drop(columns=['Sequential'])
plt.figure(figsize=(12, 6))
df_no_seq.boxplot(grid=False)
plt.ylabel('Time (ms)')
plt.title('Performance Comparison: Execution Time Distribution (Excluding Sequential)')
plt.xticks(rotation=45, ha='right')
plt.tight_layout()
plt.savefig('boxplot_no_sequential.png', dpi=300, bbox_inches='tight')

plt.figure(figsize=(12, 6))
for col in df.columns:
    plt.plot(np.arange(1, len(df)+1), df[col], linestyle=':', marker='o', label=col, alpha=0.7)
plt.ylabel('Time (ms)')
plt.xlabel('Run (index)')
plt.title('All Individual Execution Times (Dotted Lines)')
plt.legend()
plt.tight_layout()
plt.savefig('dotted.png', dpi=300, bbox_inches='tight')

plt.figure(figsize=(12, 6))
for col in df.columns:
    if col != 'Sequential':
        plt.plot(np.arange(1, len(df)+1), df[col], linestyle=':', marker='o', label=col, alpha=0.7)
plt.ylabel('Time (ms)')
plt.xlabel('Run (index)')
plt.title('All Individual Execution Times (Dotted Lines)')
plt.legend()
plt.tight_layout()
plt.savefig('dotted_no_sequential.png', dpi=300, bbox_inches='tight')

print("\n=== Statistical Analysis ===\n")

# 1. Check for normality (Shapiro-Wilk test)
print("1. Normality Test (Shapiro-Wilk):")
print("-" * 50)
for col in df.columns:
    stat, p_value = stats.shapiro(df[col])
    print(f"{col}: p-value = {p_value:.6f} {'(Normal)' if p_value > 0.05 else '(Not Normal)'}")

# 2. Test for equal variances (Levene's test)
print("\n2. Homogeneity of Variance (Levene's Test):")
print("-" * 50)
stat, p_value = stats.levene(*[df[col] for col in df.columns])
print(f"p-value = {p_value:.6f} {'(Equal variances)' if p_value > 0.05 else '(Unequal variances)'}")

# 3. Overall comparison - ANOVA (parametric) or Kruskal-Wallis (non-parametric)
print("\n3. Overall Comparison:")
print("-" * 50)

# Perform both tests
f_stat, anova_p = stats.f_oneway(*[df[col] for col in df.columns])
h_stat, kw_p = stats.kruskal(*[df[col] for col in df.columns])

print(f"One-way ANOVA: F={f_stat:.4f}, p-value={anova_p:.10f}")
print(f"Kruskal-Wallis: H={h_stat:.4f}, p-value={kw_p:.10f}")
print(f"\nConclusion: {'Significant difference exists' if kw_p < 0.05 else 'No significant difference'} (using α=0.05)")

# 4. Pairwise comparisons (Mann-Whitney U test with Bonferroni correction)
print("\n4. Pairwise Comparisons (Mann-Whitney U Test):")
print("-" * 50)

columns = df.columns.tolist()
n_comparisons = len(columns) * (len(columns) - 1) / 2
alpha_corrected = 0.05 / n_comparisons  # Bonferroni correction

print(f"Number of comparisons: {int(n_comparisons)}")
print(f"Bonferroni-corrected α: {alpha_corrected:.6f}\n")

results = []
for i, col1 in enumerate(columns):
    for col2 in columns[i+1:]:
        stat, p_value = stats.mannwhitneyu(df[col1], df[col2], alternative='two-sided')
        median_diff = df[col1].median() - df[col2].median()
        significant = "***" if p_value < alpha_corrected else ""
        results.append({
            'Comparison': f"{col1} vs {col2}",
            'Median Diff': median_diff,
            'p-value': p_value,
            'Significant': significant
        })
        print(f"{col1:20s} vs {col2:20s}: p={p_value:.6f} {significant}")

# 5. Ranking (by median)
print("\n5. Performance Ranking (by median, lower is better):")
print("-" * 50)
medians = df.median().sort_values()
for rank, (col, median) in enumerate(medians.items(), 1):
    print(f"{rank}. {col:20s}: {median:.2f} ms")

print("\n=== Analysis Complete ===")