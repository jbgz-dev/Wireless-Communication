package edu.bnbu.floorsense.collector

data class WalkNode(val id: String, val order: Int, val xM: Double?, val yM: Double?)

data class NodeVisit(
    val markId: Int,
    val nodeIndex: Int,
    val node: WalkNode,
    val wallMs: Long,
    val elapsedMs: Long,
    val automatic: Boolean,
)

class WalkProgress(nodes: List<WalkNode>, val reverse: Boolean) {
    val nodes: List<WalkNode>
    private val reached = mutableListOf<NodeVisit>()
    private var nextMarkId = 1
    private var lastActionMs: Long? = null

    init {
        require(nodes.size >= 2) { "路线至少需要起点和终点两个节点" }
        require(nodes.all { it.id.isNotBlank() } && nodes.map { it.id }.distinct().size == nodes.size) {
            "节点编号不能为空或重复"
        }
        require(nodes.all { n -> (n.xM == null || n.xM.isFinite()) && (n.yM == null || n.yM.isFinite()) }) {
            "节点坐标无效，请在路线与节点中修正"
        }
        val sorted = nodes.sortedBy { it.order }
        this.nodes = if (reverse) sorted.reversed() else sorted
    }

    val visits: List<NodeVisit> get() = reached.toList()
    val reachedCount: Int get() = reached.size
    val complete: Boolean get() = reached.size == nodes.size
    val canUndo: Boolean get() = reached.size > 1 
    val nextNode: WalkNode? get() = nodes.getOrNull(reached.size)

    fun recordNext(wallMs: Long, elapsedMs: Long): NodeVisit? {
        val node = nextNode ?: return null
        if (lastActionMs?.let { elapsedMs - it < 1000 } == true) return null
        val visit = NodeVisit(nextMarkId++, reached.size + 1, node, wallMs, elapsedMs, reached.isEmpty())
        reached.add(visit)
        lastActionMs = elapsedMs
        return visit
    }

    fun undo(elapsedMs: Long): NodeVisit? {
        if (!canUndo) return null
        lastActionMs = elapsedMs
        return reached.removeAt(reached.lastIndex)
    }
}
