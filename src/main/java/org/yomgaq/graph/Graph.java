package org.yomgaq.graph;

import java.util.*;
import static org.yomgaq.graph.Status.Profile;

public final class Graph {
    public record Vertex(int id, long osmNodeId, double lon, double lat, String level) {}
    public record Edge(int id, int from, int to, double lengthM, Status status,
                       boolean walkAllowed, boolean forward, boolean backward,
                       String kind, String osmType, long osmId, List<String> reasons) {}
    public record Arc(int target, int edge) {}
    public final List<Vertex> vertices = new ArrayList<>();
    public final List<Edge> edges = new ArrayList<>();
    public final List<List<Arc>> outgoing = new ArrayList<>();
    public final List<List<Arc>> incoming = new ArrayList<>();
    private final Map<String,Integer> keys = new HashMap<>();
    private long nextSynthetic = -1;
    public final BitSet disabled = new BitSet();

    public int vertex(long node, double lon, double lat, String level) {
        String key = node+"@"+level;
        Integer prior=keys.get(key); if(prior!=null) return prior;
        int id=vertices.size(); vertices.add(new Vertex(id,node,lon,lat,level));
        outgoing.add(new ArrayList<>()); incoming.add(new ArrayList<>()); keys.put(key,id); return id;
    }
    public int synthetic(double lon,double lat,String level) { return vertex(nextSynthetic--,lon,lat,level); }
    public Integer find(long node,String level) { return keys.get(node+"@"+level); }
    public Edge edge(int from,int to,double length,Status status,boolean walk,boolean forward,boolean backward,String kind,String osmType,long osmId,List<String> reasons) {
        Edge e=new Edge(edges.size(),from,to,length,status,walk,forward,backward,kind,osmType,osmId,List.copyOf(reasons));
        edges.add(e);
        if(forward) {outgoing.get(from).add(new Arc(to,e.id));incoming.get(to).add(new Arc(from,e.id));}
        if(backward) {outgoing.get(to).add(new Arc(from,e.id));incoming.get(from).add(new Arc(to,e.id));}
        return e;
    }
    public boolean allowed(Edge e,Profile p,boolean transit) {
        if(disabled.get(e.id))return false;
        if(e.kind.equals("transit")&&!transit)return false;
        return e.walkAllowed && e.status.permits(p);
    }
    /** Strong components, including direction restrictions on foot and public transport. */
    public int[] components(Profile profile,boolean transit) {
        int n=vertices.size(),count=0; boolean[] seen=new boolean[n]; int[] order=new int[n];
        for(int root=0;root<n;root++)if(!seen[root]) {
            ArrayDeque<int[]> stack=new ArrayDeque<>(); stack.push(new int[]{root,0}); seen[root]=true;
            while(!stack.isEmpty()) {
                int[] f=stack.peek(); List<Arc> arcs=outgoing.get(f[0]);
                if(f[1]>=arcs.size()){order[count++]=f[0];stack.pop();continue;}
                Arc a=arcs.get(f[1]++);
                if(!seen[a.target]&&allowed(edges.get(a.edge),profile,transit)){seen[a.target]=true;stack.push(new int[]{a.target,0});}
            }
        }
        int[] comp=new int[n];Arrays.fill(comp,-1);int next=0;
        for(int o=count-1;o>=0;o--)if(comp[order[o]]<0){
            ArrayDeque<Integer> stack=new ArrayDeque<>();stack.push(order[o]);comp[order[o]]=next;
            while(!stack.isEmpty()){int v=stack.pop();for(Arc a:incoming.get(v))
                if(comp[a.target]<0&&allowed(edges.get(a.edge),profile,transit)){comp[a.target]=next;stack.push(a.target);}}
            next++;
        }
        return comp;
    }
    public record Route(double distanceM,List<Integer> vertexIds,List<Integer> edgeIds) {}
    public Route route(int source,int target,Profile profile,boolean transit,double limit) {
        if(source<0||target<0||source>=vertices.size()||target>=vertices.size())return null;
        if(source==target)return new Route(0,List.of(source),List.of());
        if(outgoing.get(source).stream().noneMatch(a->allowed(edges.get(a.edge),profile,transit))||incoming.get(target).stream().noneMatch(a->allowed(edges.get(a.edge),profile,transit)))return null;
        double[] dist=new double[vertices.size()];Arrays.fill(dist,Double.POSITIVE_INFINITY);
        int[] prev=new int[vertices.size()], via=new int[vertices.size()];Arrays.fill(prev,-1);
        record Item(int vertex,double distance){}
        PriorityQueue<Item> queue=new PriorityQueue<>(Comparator.comparingDouble(Item::distance));
        dist[source]=0;queue.add(new Item(source,0));
        while(!queue.isEmpty()) {
            Item item=queue.poll(); if(item.distance>dist[item.vertex])continue;
            if(item.distance>limit)break; if(item.vertex==target)break;
            for(Arc arc:outgoing.get(item.vertex)) {Edge e=edges.get(arc.edge);
                if(!allowed(e,profile,transit))continue;
                double d=item.distance+e.lengthM;
                if(d<dist[arc.target]&&d<=limit){dist[arc.target]=d;prev[arc.target]=item.vertex;via[arc.target]=e.id;queue.add(new Item(arc.target,d));}
            }
        }
        if(!Double.isFinite(dist[target]))return null;
        List<Integer> vs=new ArrayList<>(),es=new ArrayList<>();int v=target;
        while(v!=source){vs.add(v);es.add(via[v]);v=prev[v];if(v<0)return null;}
        vs.add(source);Collections.reverse(vs);Collections.reverse(es);return new Route(dist[target],vs,es);
    }
}
