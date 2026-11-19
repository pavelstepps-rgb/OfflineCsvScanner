package cz.dxffinder

import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.recyclerview.widget.RecyclerView
import cz.dxffinder.data.DxfFile
import cz.dxffinder.databinding.ItemDxfFileBinding

class FileAdapter(private val onClick: (DxfFile) -> Unit) :
    RecyclerView.Adapter<FileAdapter.FileViewHolder>() {
    private val items = mutableListOf<DxfFile>()

    fun submit(list: List<DxfFile>) {
        items.clear(); items.addAll(list); notifyDataSetChanged()
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int) =
        FileViewHolder(ItemDxfFileBinding.inflate(LayoutInflater.from(parent.context), parent, false))

    override fun onBindViewHolder(holder: FileViewHolder, position: Int) = holder.bind(items[position])
    override fun getItemCount() = items.size

    inner class FileViewHolder(private val binding: ItemDxfFileBinding) :
        RecyclerView.ViewHolder(binding.root) {
        fun bind(file: DxfFile) {
            binding.fileName.text = file.name
            binding.filePath.text = file.path
            binding.root.setOnClickListener { onClick(file) }
        }
    }
}
