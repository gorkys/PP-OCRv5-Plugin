package com.gorkys.ppocrv5;

import java.util.List;

final class CtcLabelDecoder {
    private final List<String> labels;

    CtcLabelDecoder(List<String> labels) {
        this.labels = labels;
    }

    DecodeResult decode(float[][] logits) {
        StringBuilder builder = new StringBuilder();
        float scoreSum = 0f;
        int scoreCount = 0;
        int previousIndex = -1;
        for (float[] timestep : logits) {
            SoftmaxResult softmax = softmaxArgmax(timestep);
            int bestIndex = softmax.index;
            float bestScore = softmax.score;
            if (bestIndex > 0 && bestIndex != previousIndex) {
                int labelIndex = bestIndex - 1;
                if (labelIndex >= 0 && labelIndex < labels.size()) {
                    builder.append(labels.get(labelIndex));
                    scoreSum += bestScore;
                    scoreCount++;
                }
            }
            previousIndex = bestIndex;
        }
        float score = scoreCount == 0 ? 0f : scoreSum / scoreCount;
        return new DecodeResult(builder.toString(), score);
    }

    private SoftmaxResult softmaxArgmax(float[] logits) {
        float maxLogit = Float.NEGATIVE_INFINITY;
        int maxIndex = 0;
        for (int i = 0; i < logits.length; i++) {
            if (logits[i] > maxLogit) {
                maxLogit = logits[i];
                maxIndex = i;
            }
        }
        double sumExp = 0d;
        for (float logit : logits) {
            sumExp += Math.exp(logit - maxLogit);
        }
        float probability = (float) (Math.exp(logits[maxIndex] - maxLogit) / sumExp);
        return new SoftmaxResult(maxIndex, probability);
    }

    static final class DecodeResult {
        final String text;
        final float score;

        DecodeResult(String text, float score) {
            this.text = text;
            this.score = score;
        }
    }

    private static final class SoftmaxResult {
        final int index;
        final float score;

        private SoftmaxResult(int index, float score) {
            this.index = index;
            this.score = score;
        }
    }
}
