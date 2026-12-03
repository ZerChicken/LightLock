package io.github.zerchicken.lightlock.recorder

/** Structure of one node of a snapshot: no displayed text, only what the engine could key on. */
data class SnapshotNode(
    val depth: Int,
    val cls: String?,
    val id: String?,
    val flags: String,
    val left: Int,
    val top: Int,
    val right: Int,
    val bottom: Int,
    val children: Int,
    val collection: CollectionDims?,
)

data class CollectionDims(val rows: Int, val columns: Int, val hierarchical: Boolean)

object SnapshotFormat {
    /** One `s` line: when it was taken, what it cost, whether it was cut short, and the node list. */
    fun line(t: Long, costMs: Long, truncated: Boolean, nodes: List<SnapshotNode>): String =
        JsonObj()
            .str("k", "s")
            .long("t", t)
            .long("ms", costMs)
            .int("n", nodes.size)
            .bool("trunc", truncated)
            .raw("nodes", JsonObj.array(nodes.map { nodeJson(it) }))
            .toString()

    private fun nodeJson(node: SnapshotNode): JsonObj {
        val o = JsonObj()
            .int("d", node.depth)
            .str("cls", node.cls)
            .str("id", node.id)
            .str("fl", node.flags)
            .raw("b", "[${node.left},${node.top},${node.right},${node.bottom}]")
            .int("n", node.children)
        node.collection?.let {
            o.raw("ci", JsonObj().int("r", it.rows).int("c", it.columns).bool("h", it.hierarchical).toString())
        }
        return o
    }
}
