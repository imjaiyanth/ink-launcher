package app.ink.launcher

import android.content.Context
import android.content.res.ColorStateList
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.BaseAdapter
import android.widget.ImageView
import android.widget.TextView

class AppListAdapter(
    private val context: Context,
    private val icons: IconCache,
) : BaseAdapter() {
    var items: List<AppEntry> = emptyList()
        set(v) { field = v; notifyDataSetChanged() }
    var showIcons = true
    var tint: ColorStateList = ColorStateList.valueOf(Ui.fg(context))

    private val inflater = LayoutInflater.from(context)

    override fun getCount() = items.size
    override fun getItem(position: Int) = items[position]
    override fun getItemId(position: Int) = items[position].key.hashCode().toLong()
    override fun hasStableIds() = true

    override fun getView(position: Int, convertView: View?, parent: ViewGroup): View {
        val v = convertView ?: inflater.inflate(R.layout.item_app, parent, false)
        val e = items[position]
        v.findViewById<TextView>(R.id.label).text = e.label
        val iv = v.findViewById<ImageView>(R.id.icon)
        bindIcon(iv, e, icons, showIcons, tint)
        return v
    }

    companion object {
        fun bindIcon(iv: ImageView, e: AppEntry, icons: IconCache, show: Boolean, tint: ColorStateList) {
            if (!show) {
                iv.visibility = View.GONE
                return
            }
            iv.visibility = View.VISIBLE
            iv.imageTintList = tint
            iv.setImageBitmap(icons.get(e.key))
        }
    }
}
