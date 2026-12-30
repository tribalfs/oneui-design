package dev.oneuiproject.oneuiexample.ui.main

import android.os.Bundle
import android.view.ViewGroup
import android.widget.SectionIndexer
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.sec.sesl.tester.R
import dev.oneuiproject.oneui.layout.ToolbarLayout

/** Debug-only reproduction screen with uniform rows and no spacer/indexer offsets. */
class FastScrollerTestActivity : AppCompatActivity() {
    lateinit var toolbar: ToolbarLayout
    lateinit var recycler: RecyclerView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_fast_scroller_test)
        toolbar = findViewById(R.id.test_fast_scroll_toolbar)
        recycler = findViewById<RecyclerView>(R.id.test_fast_scroll_recycler).apply {
            layoutManager = LinearLayoutManager(context)
            adapter = Rows()
            seslSetFastScrollerEnabled(true)
        }
        toolbar.bindScrollable(recycler)
    }

    private class Rows : RecyclerView.Adapter<RecyclerView.ViewHolder>(), SectionIndexer {
        override fun getItemCount() = 200
        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int) =
            object : RecyclerView.ViewHolder(TextView(parent.context).apply {
                layoutParams = RecyclerView.LayoutParams(-1, 120)
            }) {}
        override fun onBindViewHolder(holder: RecyclerView.ViewHolder, position: Int) {
            (holder.itemView as TextView).text = "Row $position"
        }

        override fun getSections() = arrayOf("A", "F", "W")
        override fun getPositionForSection(sectionIndex: Int) = when (sectionIndex) {
            0 -> 0
            1 -> 80
            else -> 180
        }
        override fun getSectionForPosition(position: Int) = when {
            position < 80 -> 0
            position < 180 -> 1
            else -> 2
        }
    }
}
