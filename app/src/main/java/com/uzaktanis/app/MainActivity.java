package com.uzaktanis.app;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.BaseAdapter;
import android.widget.Button;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.TextView;
import android.widget.Toast;

import java.util.ArrayList;
import java.util.List;

public class MainActivity extends Activity implements Engine.Listener {
    static final int[] TAB_STATUS = {Db.NEW_TR, Db.NEW_WORLD, Db.FAV, Db.APPLIED, Db.REJECTED};
    static final String[] TAB_NAME = {"🇹🇷 Türkiye", "🌍 Dünya", "⭐ Favori", "✅ Başvuru", "✖ Elendi"};
    static final int TABS = 5;

    int tab = 0;
    /** all: sekmedeki bütün ilanlar; items: arama ve süzgeçten geçip ekranda görünenler */
    List<Job> all = new ArrayList<>(), items = new ArrayList<>();
    String query = "";
    boolean trOnly;
    EditText search;
    Button clear, trOnlyBtn;
    TextView shown;
    Button[] tabs = new Button[TABS];
    TextView status, empty;
    Button refreshBtn;
    ListView list;
    Adapter adapter;
    long batchStart;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        getWindow().setStatusBarColor(Ui.BG);
        Context c = this;
        LinearLayout root = Ui.column(c);
        root.setBackgroundColor(Ui.BG);
        int p = Ui.dp(c, 12);
        root.setPadding(p, p, p, 0);

        LinearLayout head = Ui.row(c);
        TextView title = Ui.text(c, "Uzaktan İş", 24, Ui.TEXT, true);
        title.setSingleLine(true);
        Ui.capSize(title, 24);
        head.addView(title, new LinearLayout.LayoutParams(0, -2, 1));
        Button set = Ui.button(c, "⚙", Ui.CARD);
        set.setOnClickListener(v -> startActivity(new Intent(this, SettingsActivity.class)));
        narrow(set);
        Ui.capSize(set, 16);
        LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(-2, -2);
        slp.rightMargin = Ui.dp(c, 6);
        head.addView(set, slp);
        Button more = Ui.button(c, "🌐", Ui.CARD);
        more.setOnClickListener(v -> otherSites());
        narrow(more);
        Ui.capSize(more, 16);
        LinearLayout.LayoutParams mlp = new LinearLayout.LayoutParams(-2, -2);
        mlp.rightMargin = Ui.dp(c, 6);
        head.addView(more, mlp);
        refreshBtn = Ui.button(c, "⟳ Yenile", Ui.ACCENT);
        Ui.capSize(refreshBtn, 16);
        refreshBtn.setOnClickListener(v -> startRefresh());
        head.addView(refreshBtn);
        root.addView(head);

        status = Ui.text(c, "", 13, Ui.MUTED, false);
        root.addView(status, Ui.matchWrap(c, 6));

        LinearLayout tabRow = Ui.row(c);
        for (int i = 0; i < TABS; i++) {
            final int idx = i;
            Button t = Ui.button(c, TAB_NAME[i], Ui.CARD);
            Ui.capSize(t, 11);
            t.setPadding(Ui.dp(c, 2), Ui.dp(c, 6), Ui.dp(c, 2), Ui.dp(c, 6));
            t.setOnClickListener(v -> { tab = idx; reload(); });
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, -2, 1);
            if (i > 0) lp.leftMargin = Ui.dp(c, 3);
            tabRow.addView(t, lp);
            tabs[i] = t;
        }
        root.addView(tabRow, Ui.matchWrap(c, 10));
        root.addView(filterRow(c), Ui.matchWrap(c, 8));
        shown = Ui.text(c, "", 12, Ui.MUTED, false);
        root.addView(shown, Ui.matchWrap(c, 4));
        // Açılışta arama kutusu seçili olup klavyeyi açmasın
        root.setFocusableInTouchMode(true);
        root.requestFocus();

        FrameLayout frame = new FrameLayout(c);
        list = new ListView(c);
        list.setDivider(null);
        list.setBackgroundColor(Ui.BG);
        list.setSelector(android.R.color.transparent);
        adapter = new Adapter();
        list.setAdapter(adapter);
        empty = Ui.text(c, "", 15, Ui.MUTED, false);
        empty.setGravity(Gravity.CENTER);
        int ep = Ui.dp(c, 24);
        empty.setPadding(ep, ep, ep, ep);
        frame.addView(list, new FrameLayout.LayoutParams(-1, -1));
        frame.addView(empty, new FrameLayout.LayoutParams(-1, -1));
        list.setEmptyView(empty);
        LinearLayout.LayoutParams flp = new LinearLayout.LayoutParams(-1, 0, 1);
        flp.topMargin = Ui.dp(c, 8);
        root.addView(frame, flp);

        setContentView(root);

        Engine.listener = this;
        Engine.classifyPending(this);
        long last = Engine.prefs(this).getLong("lastRefresh", 0);
        if (System.currentTimeMillis() - last > 3 * 3600000L) {
            startRefresh();
        } else {
            status.setText("Son yenileme: " + Util.ago(last) +" · yeni ilanlar için ⟳ Yenile");
            Engine.translateTitles(this);
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        Engine.listener = this;
        refreshBtn.setEnabled(!Engine.refreshing.get());
        try {
            Db.get(this).cleanup();
        } catch (Exception ignored) { }
        reload();
    }

    @Override
    protected void onDestroy() {
        if (Engine.listener == this) Engine.listener = null;
        super.onDestroy();
    }

    /** Android düğmelere en az 88dp genişlik veriyor; dar ekranda başlık üç satıra bölünüyordu. */
    static void narrow(Button b) {
        b.setMinWidth(0);
        b.setMinimumWidth(0);
    }

    /** Arama kutusu + yalnızca Türkiye sekmesinde görünen "Türkiye'ye özel" düğmesi. */
    LinearLayout filterRow(Context c) {
        trOnly = Engine.prefs(this).getBoolean("trOnlyList", false);
        LinearLayout row = Ui.row(c);
        search = new EditText(c);
        search.setHint("🔎 Başlık, şirket, şehir ara");
        search.setHintTextColor(Ui.MUTED);
        search.setTextColor(Ui.TEXT);
        search.setTextSize(14);
        search.setSingleLine(true);
        search.setImeOptions(android.view.inputmethod.EditorInfo.IME_ACTION_SEARCH);
        search.setBackground(Ui.round(Ui.CARD, Ui.dp(c, 10)));
        search.setPadding(Ui.dp(c, 12), Ui.dp(c, 9), Ui.dp(c, 12), Ui.dp(c, 9));
        search.addTextChangedListener(new android.text.TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int a, int b, int n) { }
            @Override public void onTextChanged(CharSequence s, int a, int b, int n) { }
            @Override public void afterTextChanged(android.text.Editable e) {
                query = e.toString();
                applyFilter();
                list.setSelection(0);
            }
        });
        search.setOnEditorActionListener((v, id, ev) -> { hideKeyboard(); return true; });
        row.addView(search, new LinearLayout.LayoutParams(0, -2, 1));

        clear = Ui.button(c, "✕", Ui.CARD);
        clear.setTextSize(14);
        clear.setOnClickListener(v -> { search.setText(""); hideKeyboard(); });
        LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(Ui.dp(c, 44), -2);
        clp.leftMargin = Ui.dp(c, 4);
        row.addView(clear, clp);

        trOnlyBtn = Ui.button(c, "Türkiye'ye özel", Ui.CARD);
        trOnlyBtn.setTextSize(13);
        trOnlyBtn.setOnClickListener(v -> {
            trOnly = !trOnly;
            Engine.prefs(this).edit().putBoolean("trOnlyList", trOnly).apply();
            applyFilter();
            list.setSelection(0);
        });
        LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(-2, -2);
        tlp.leftMargin = Ui.dp(c, 4);
        row.addView(trOnlyBtn, tlp);
        return row;
    }

    void hideKeyboard() {
        search.clearFocus();
        android.view.inputmethod.InputMethodManager im =
                (android.view.inputmethod.InputMethodManager) getSystemService(INPUT_METHOD_SERVICE);
        if (im != null) im.hideSoftInputFromWindow(search.getWindowToken(), 0);
    }

    /** Listeyi arama kutusuna ve süzgece göre daraltır. */
    void applyFilter() {
        boolean trTab = TAB_STATUS[tab] == Db.NEW_TR;
        boolean searching = !query.trim().isEmpty(), only = trTab && trOnly;
        items = Filter.apply(all, query, only);
        adapter.notifyDataSetChanged();
        clear.setVisibility(query.isEmpty() ? View.GONE : View.VISIBLE);
        trOnlyBtn.setVisibility(trTab ? View.VISIBLE : View.GONE);
        trOnlyBtn.setText(only ? "✓ Türkiye'ye özel" : "Türkiye'ye özel");
        trOnlyBtn.setBackground(Ui.round(only ? Ui.ACCENT : Ui.CARD, Ui.dp(this, 10)));
        shown.setVisibility(searching || only ? View.VISIBLE : View.GONE);
        shown.setText(all.size() + " ilandan " + items.size() + " tanesi gösteriliyor"
                + (only ? " (başka ülkelere de açık olanlar gizli)" : ""));
        if ((searching || only) && !all.isEmpty()) {
            empty.setText(searching ? "Aramana uyan ilan yok." : "Yalnızca Türkiye'ye açık ilan yok.\n\"Türkiye'ye özel\" düğmesine basıp hepsini görebilirsin.");
        } else {
            setEmptyText();
        }
    }

    /** Otomatik okunamayan büyük siteler: hazır filtreli aramayı tarayıcıda açar. */
    void otherSites() {
        final String[] names = {
                "Google İş Arama – Türkiye uzaktan (Kariyer.net vb. dahil)",
                "LinkedIn – Türkiye, uzaktan, son 15 gün",
                "LinkedIn – Dünya geneli, uzaktan, son 15 gün",
                "Indeed Türkiye – uzaktan, son 14 gün",
                "Yenibiris – uzaktan ilanlar",
                "Techcareer – uzaktan ilanlar",
                "Google İş Arama – dünya geneli remote"};
        final String[] urls = {
                "https://www.google.com/search?q=" + android.net.Uri.encode("uzaktan iş ilanları") + "&ibp=htl;jobs",
                "https://www.linkedin.com/jobs/search/?location=T%C3%BCrkiye&f_WT=2&f_TPR=r1296000",
                "https://www.linkedin.com/jobs/search/?location=Worldwide&f_WT=2&f_TPR=r1296000",
                "https://tr.indeed.com/jobs?q=uzaktan&l=&fromage=14",
                "https://www.yenibiris.com/is-ilanlari/uzaktan",
                "https://www.techcareer.net/en/jobs/uzaktan",
                "https://www.google.com/search?q=" + android.net.Uri.encode("remote jobs worldwide") + "&ibp=htl;jobs"};
        new android.app.AlertDialog.Builder(this)
                .setTitle("Diğer siteler (tarayıcıda açılır)")
                .setItems(names, (d, w) -> {
                    try {
                        startActivity(new Intent(Intent.ACTION_VIEW, android.net.Uri.parse(urls[w])));
                    } catch (Exception e) {
                        Toast.makeText(this, "Açılamadı", Toast.LENGTH_SHORT).show();
                    }
                })
                .setNegativeButton("Kapat", null)
                .show();
    }

    void startRefresh() {
        if (Engine.refresh(this)) {
            refreshBtn.setEnabled(false);
            status.setText("İlanlar toplanıyor…");
        }
    }

    @Override
    public void status(String msg, boolean reloadList, boolean refreshDone) {
        runOnUiThread(() -> {
            if (isFinishing()) return;
            if (msg != null) status.setText(msg);
            if (refreshDone) refreshBtn.setEnabled(true);
            if (reloadList) reload();
        });
    }

    void reload() {
        batchStart = Engine.prefs(this).getLong("batchStart", 0);
        all = Db.get(this).list(TAB_STATUS[tab], Engine.onlyTR(this));
        updateTabs();
        applyFilter();
    }

    void setEmptyText() {
        if (Db.isNewTab(TAB_STATUS[tab]) && !Engine.refreshing.get() && Engine.noNet) {
            empty.setText("📡 İlanlar alınamadı: internet bağlantısı yok.\nBağlanınca ⟳ Yenile'ye bas.");
            return;
        }
        switch (TAB_STATUS[tab]) {
            case Db.NEW_TR:
                empty.setText(Engine.refreshing.get() ? "İlanlar toplanıyor…"
                        : "Şu an Türkiye'yi açıkça yazan yeni ilan yok.\n⟳ Yenile ile yenilerini ara.");
                break;
            case Db.NEW_WORLD:
                empty.setText(Engine.refreshing.get() ? "İlanlar toplanıyor…"
                        : "Şu an dünya geneli yeni ilan yok.\nBurada ülke şartı koymayan (her yerden başvurulabilen) uzaktan ilanlar listelenir.\n⟳ Yenile ile yenilerini ara.");
                break;
            case Db.FAV:
                empty.setText("Henüz favori yok.\nBeğendiğin ilanda ⭐ Favori'ye bas.\nFavoriler 1 ay sonra otomatik silinir; başvurduğunda Başvurular'a taşı.");
                break;
            case Db.APPLIED:
                empty.setText("Henüz başvuru yok.\nFavorilerde başvurduğun ilana ✅ Başvurdum de.");
                break;
            default:
                empty.setText("Elenen ilan yok.\nElenen ilanlar 7 gün sonra otomatik silinir.");
        }
    }

    void updateTabs() {
        int[] n = Db.get(this).counts(Engine.onlyTR(this));
        for (int i = 0; i < TABS; i++) {
            tabs[i].setText(TAB_NAME[i] + "\n" + n[i]);
            tabs[i].setBackground(Ui.round(i == tab ? Ui.ACCENT : Ui.CARD, Ui.dp(this, 10)));
        }
    }

    void move(Job j, int to) {
        Db.get(this).setStatus(j.key, to);
        all.remove(j);
        applyFilter();
        updateTabs();
        String m;
        switch (to) {
            case Db.FAV: m = "⭐ Favorilere eklendi"; break;
            case Db.APPLIED: m = "✅ Başvurulara taşındı"; break;
            case Db.REJECTED: m = "✖ Elendi"; break;
            default: m = "↩ Yeni ilanlara geri alındı";
        }
        Toast.makeText(this, m, Toast.LENGTH_SHORT).show();
    }

    void open(Job j) {
        Intent i = new Intent(this, DetailActivity.class);
        i.putExtra("key", j.key);
        startActivity(i);
    }

    class Adapter extends BaseAdapter {
        @Override public int getCount() { return items.size(); }
        @Override public Object getItem(int i) { return items.get(i); }
        @Override public long getItemId(int i) { return i; }

        @Override
        public View getView(int pos, View cv, ViewGroup parent) {
            Holder h;
            if (cv == null) {
                h = new Holder();
                cv = h.build(MainActivity.this);
                cv.setTag(h);
            } else {
                h = (Holder) cv.getTag();
            }
            h.bind(items.get(pos));
            return cv;
        }
    }

    class Holder {
        TextView badge, title, orig, meta, elig;
        Button b1, b2;
        Job job;

        View build(Context c) {
            LinearLayout outer = Ui.column(c);
            outer.setPadding(0, Ui.dp(c, 4), 0, Ui.dp(c, 4));
            LinearLayout card = Ui.column(c);
            card.setBackground(Ui.round(Ui.CARD, Ui.dp(c, 14)));
            int p = Ui.dp(c, 14);
            card.setPadding(p, p, p, p);

            badge = Ui.text(c, "YENİ", 11, Ui.GREEN, true);
            card.addView(badge);
            title = Ui.text(c, "", 17, Ui.TEXT, true);
            card.addView(title);
            orig = Ui.text(c, "", 12, Ui.MUTED, false);
            card.addView(orig, Ui.matchWrap(c, 2));
            meta = Ui.text(c, "", 13, Ui.MUTED, false);
            card.addView(meta, Ui.matchWrap(c, 6));
            elig = Ui.text(c, "", 13, Ui.GREEN, true);
            card.addView(elig, Ui.matchWrap(c, 4));

            LinearLayout btns = Ui.row(c);
            b1 = Ui.button(c, "", Ui.AMBER);
            b2 = Ui.button(c, "", Ui.RED);
            b1.setTextSize(14);
            b2.setTextSize(14);
            LinearLayout.LayoutParams l1 = new LinearLayout.LayoutParams(0, -2, 1);
            LinearLayout.LayoutParams l2 = new LinearLayout.LayoutParams(0, -2, 1);
            l2.leftMargin = Ui.dp(c, 8);
            btns.addView(b1, l1);
            btns.addView(b2, l2);
            card.addView(btns, Ui.matchWrap(c, 10));

            card.setOnClickListener(v -> { if (job != null) open(job); });
            b1.setOnClickListener(v -> { if (job != null) move(job, (Integer) b1.getTag()); });
            b2.setOnClickListener(v -> { if (job != null) move(job, (Integer) b2.getTag()); });

            outer.addView(card, new LinearLayout.LayoutParams(-1, -2));
            return outer;
        }

        void bind(Job j) {
            job = j;
            int st = TAB_STATUS[tab];
            boolean isNew = Db.isNewTab(st) && batchStart > 0 && j.addedTs >= batchStart;
            boolean big = j.key != null && j.key.startsWith("jsearch:");
            if (big || isNew) {
                badge.setVisibility(View.VISIBLE);
                badge.setText((isNew ? "YENİ  " : "") + (big ? "🔵 " + j.source + " üzerinden" : ""));
            } else {
                badge.setVisibility(View.GONE);
            }
            title.setText(j.shownTitle());
            boolean translated = j.titleTr != null && !j.titleTr.equals(j.title);
            orig.setText(j.titleTr == null ? "(çevriliyor…)" : j.title);
            orig.setVisibility(translated || j.titleTr == null ? View.VISIBLE : View.GONE);

            StringBuilder m = new StringBuilder();
            if (!j.company.isEmpty()) m.append("🏢 ").append(j.company).append('\n');
            String loc = j.shownLocation();
            if (!loc.isEmpty()) m.append("📍 ").append(loc).append('\n');
            if (!j.salary.isEmpty()) m.append("💰 ").append(j.salary).append('\n');
            m.append("🕒 ").append(Util.ago(j.pubTs)).append(" · ").append(Util.sourceName(j.source));
            long base = -1;
            int days = 0;
            if (Db.isNewTab(st)) { base = j.addedTs; days = 30; }
            else if (st == Db.FAV) { base = j.statusTs; days = 30; }
            else if (st == Db.REJECTED) { base = j.statusTs; days = 7; }
            if (base > 0) {
                long left = days - (System.currentTimeMillis() - base) / Db.DAY;
                m.append("\n⏳ ").append(left <= 0 ? "bugün silinecek" : left + " gün sonra otomatik silinir");
            }
            if (st == Db.APPLIED) m.append("\n✅ Başvuru: ").append(Util.date(j.appliedTs));
            meta.setText(m.toString());
            elig.setText(Elig.label(j.elig, j.eligNote));
            elig.setTextColor(Elig.color(j.elig));

            switch (st) {
                case Db.NEW_TR:
                case Db.NEW_WORLD:
                    setBtn(b1, "⭐ Favori", Ui.AMBER, Db.FAV);
                    setBtn(b2, "✖ Ele", Ui.RED, Db.REJECTED);
                    break;
                case Db.FAV:
                    setBtn(b1, "✅ Başvurdum", Ui.GREEN, Db.APPLIED);
                    setBtn(b2, "✖ Ele", Ui.RED, Db.REJECTED);
                    break;
                case Db.APPLIED:
                    setBtn(b1, "↩ Favorilere geri al", Ui.MUTED, Db.FAV);
                    b2.setVisibility(View.GONE);
                    break;
                default:
                    setBtn(b1, "↩ Geri al", Ui.MUTED, Db.NEW);
                    b2.setVisibility(View.GONE);
            }
        }

        void setBtn(Button b, String text, int color, int to) {
            b.setVisibility(View.VISIBLE);
            b.setText(text);
            b.setBackground(Ui.round(color, Ui.dp(MainActivity.this, 12)));
            b.setTag(to);
        }
    }
}
