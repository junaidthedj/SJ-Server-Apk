package com.sjserver.app

import android.graphics.Color
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.TextView
import androidx.recyclerview.widget.RecyclerView

class ServerAdapter(
    private var items: MutableList<ServerEntry>,
    private var defaultId: String,
    private val onOpen: (ServerEntry) -> Unit,
    private val onSetDefault: (ServerEntry) -> Unit,
    private val onEdit: (ServerEntry) -> Unit,
    private val onDelete: (ServerEntry) -> Unit
) : RecyclerView.Adapter<ServerAdapter.VH>() {

    class VH(v: View) : RecyclerView.ViewHolder(v) {
        val statusDot: View = v.findViewById(R.id.statusDot)
        val tvName: TextView = v.findViewById(R.id.tvSrvName)
        val tvDefaultBadge: TextView = v.findViewById(R.id.tvDefaultBadge)
        val tvUrl: TextView = v.findViewById(R.id.tvSrvUrl)
        val tvPing: TextView = v.findViewById(R.id.tvPingStatus)
        val btnOpen: Button = v.findViewById(R.id.btnConnect)
        val btnDefault: Button = v.findViewById(R.id.btnSetDefault)
        val btnEdit: Button = v.findViewById(R.id.btnEditSrv)
        val btnDel: Button = v.findViewById(R.id.btnDelSrv)
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): VH {
        val v = LayoutInflater.from(parent.context).inflate(R.layout.item_server, parent, false)
        return VH(v)
    }

    override fun getItemCount(): Int = items.size

    override fun onBindViewHolder(h: VH, pos: Int) {
        val s = items[pos]
        h.tvName.text = s.name
        h.tvUrl.text = s.url
        h.tvPing.text = s.pingStatus
        val isDef = (s.id == defaultId)
        h.tvDefaultBadge.visibility = if (isDef) View.VISIBLE else View.GONE
        h.btnDefault.isEnabled = !isDef
        h.btnDefault.alpha = if (isDef) 0.45f else 1f

        when (s.isOnline) {
            true -> h.statusDot.setBackgroundColor(Color.parseColor("#22C55E"))
            false -> h.statusDot.setBackgroundColor(Color.parseColor("#EF4444"))
            null -> h.statusDot.setBackgroundColor(Color.parseColor("#94A3B8"))
        }

        h.btnOpen.setOnClickListener { onOpen(s) }
        h.btnDefault.setOnClickListener { onSetDefault(s) }
        h.btnEdit.setOnClickListener { onEdit(s) }
        h.btnDel.setOnClickListener { onDelete(s) }
    }

    fun updateData(newItems: MutableList<ServerEntry>, newDefaultId: String) {
        items = newItems
        defaultId = newDefaultId
        notifyDataSetChanged()
    }
}
