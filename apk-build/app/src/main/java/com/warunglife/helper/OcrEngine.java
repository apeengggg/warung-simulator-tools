package com.warunglife.helper;

import android.graphics.Bitmap;
import android.graphics.Rect;
import android.util.Log;

import com.google.android.gms.tasks.OnCompleteListener;
import com.google.android.gms.tasks.Task;
import com.google.mlkit.vision.common.InputImage;
import com.google.mlkit.vision.text.Text;
import com.google.mlkit.vision.text.TextRecognition;
import com.google.mlkit.vision.text.TextRecognizer;
import com.google.mlkit.vision.text.latin.TextRecognizerOptions;

import java.util.ArrayList;
import java.util.List;

/** ML Kit Latin-script text recognition wrapper. */
public class OcrEngine {
    private static final String TAG = "OcrEngine";
    private static TextRecognizer recognizer;

    public interface OcrCallback {
        void onResult(String fullText, List<TextBlock> blocks);
    }

    public static class TextBlock {
        public String text;
        public Rect rect;
        public TextBlock(String t, Rect r) { text = t; rect = r; }
    }

    public static synchronized TextRecognizer get() {
        if (recognizer == null) {
            recognizer = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS);
        }
        return recognizer;
    }

    public static void recognize(Bitmap bmp, final OcrCallback cb) {
        if (bmp == null) { cb.onResult("", new ArrayList<TextBlock>()); return; }
        InputImage img = InputImage.fromBitmap(bmp, 0);
        get().process(img).addOnCompleteListener(new OnCompleteListener<Text>() {
            @Override
            public void onComplete(Task<Text> task) {
                if (!task.isSuccessful()) {
                    Log.e(TAG, "OCR fail", task.getException());
                    cb.onResult("", new ArrayList<TextBlock>());
                    return;
                }
                Text res = task.getResult();
                List<TextBlock> blocks = new ArrayList<>();
                for (Text.TextBlock b : res.getTextBlocks()) {
                    blocks.add(new TextBlock(b.getText(), b.getBoundingBox()));
                }
                cb.onResult(res.getText(), blocks);
            }
        });
    }
}
