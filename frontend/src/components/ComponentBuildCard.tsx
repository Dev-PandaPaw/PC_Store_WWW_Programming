import { useState } from 'react'
import { Link } from 'react-router-dom'
import { Check, ChevronDown, Image, List, ArrowUpRight, TriangleAlert } from 'lucide-react'
import type { AdvisorProduct, ComponentBuild } from '../services/aiAdvisor'
import { resolveProductImage } from '../assets/productImages'
import { formatVND } from '../utils/cart'

/** A composition of real catalog photos; never presented as a render of the assembled machine. */
export default function ComponentBuildCard({build: recommended, products: initialProducts}: {build: ComponentBuild; products: AdvisorProduct[]}) {
  const [preview, setPreview] = useState(false)
  const [selected, setSelected] = useState(0)
  const options = [{build: recommended, products: initialProducts}, ...(recommended.alternatives ?? [])]
  const {build, products} = options[selected] ?? options[0]
  const items = build.items.flatMap(item => {
    const product = products.find(product => product.id === item.productId)
    return product ? [{...item, product}] : []
  })
  if (build.status === 'no_match' || !items.length) return null
  const pcCase = items.find(item => item.category === 'case')
  const showroomUrl = '/build-pc/3d?' + new URLSearchParams({
    parts: items.map(item => item.product.slug).join(','),
  })
  const pending = build.checks.filter(check => check.status !== 'passed').length
  const workloadLabels = build.workloads?.map(workload => workload.secondary ? `${workload.label} (phụ)` : workload.label)
  const fitReasons = build.fitReasons ?? items.flatMap(item => {
    const decision = build.decisions?.find(entry => entry.productId === item.productId)
    if (!decision?.matchedRequirements.length || !decision.advantages.length) return []
    return [{title: `${item.label} cho ${decision.matchedRequirements.join(', ')}`, detail: decision.advantages.join(' ')}]
  }).slice(0, 3)
  const profiles = {closest_budget: 'Sát ngân sách nhất', best_value: 'Tốt nhất trong tầm giá', balanced: 'Cân bằng', economy: 'Tiết kiệm', workload: 'Ưu tiên tác vụ', alternative: 'Phương án khác'}
  return <section className="ai-build" aria-label="Cấu hình PC từ linh kiện rời">
    <header className="ai-build__header">
      <div><h3>{options.length === 1 && build.profile ? profiles[build.profile] : `${items.length} linh kiện`}{items.some(item=>item.category==='vga') ? '' : ' · Đồ họa tích hợp'}</h3></div>
      <div className="ai-build__total"><strong>{formatVND(build.total)}</strong><span>Còn {formatVND(Math.max(0, build.budget-build.total))} trong ngân sách</span></div>
    </header>
    {options.length > 1 && <div className="ai-build__toolbar ai-build__variants" role="group" aria-label="So sánh các cấu hình">
      {options.map((option,index)=><button key={index} type="button" aria-pressed={selected===index} className={selected===index ? 'is-active' : ''}
        onClick={()=>setSelected(index)}>{option.build.profile ? profiles[option.build.profile] : `Phương án ${index+1}`} · {formatVND(option.build.total)}</button>)}
    </div>}
    <div className="ai-build__toolbar" role="group" aria-label="Cách xem cấu hình">
      <button type="button" className={!preview?'is-active':''} aria-pressed={!preview} onClick={()=>setPreview(false)}><List size={16}/>Danh sách linh kiện</button>
      <button type="button" className={preview?'is-active':''} aria-pressed={preview} onClick={()=>setPreview(true)}><Image size={16}/>Xem ảnh cấu hình</button>
      <Link className="ai-build__showroom" to={showroomUrl}>Xem trong showroom 3D <ArrowUpRight size={14}/></Link>
    </div>
    {preview && <figure className="ai-build__preview">
      <div className="ai-build__composition">
        {pcCase && <Link className="ai-build__case" to={pcCase.product.url}><img src={resolveProductImage(pcCase.product.image)} alt={pcCase.product.name}/><span>Vỏ máy đã chọn</span></Link>}
        <div className="ai-build__parts">{items.filter(item=>item.category!=='case').map(item=><Link key={item.productId} to={item.product.url} title={item.product.name}><img src={resolveProductImage(item.product.image)} alt={item.product.name} loading="lazy"/><span>{item.label}</span></Link>)}</div>
      </div>
      <figcaption>Ảnh sản phẩm trong cấu hình. Đây là minh họa các linh kiện đã chọn, chưa phải ảnh máy sau khi lắp.</figcaption>
    </figure>}
    {!preview && <ol className="ai-build__list">{items.map(item=>{
      const decision = build.decisions?.find(entry => entry.productId === item.productId)
      const details = [...(decision?.tradeOffs ?? []), ...(decision?.limitations ?? [])]
      const evidence = decision?.evidenceIds.filter(id => !id.startsWith('CATALOG:')) ?? []
      return <li key={item.productId}>
      <Link className="ai-build__photo" to={item.product.url}><img src={resolveProductImage(item.product.image)} alt="" loading="lazy" width="64" height="64"/></Link>
      <div className="ai-build__product"><span>{item.label} · SL {item.quantity}</span><Link to={item.product.url}>{item.product.name}</Link><small>{item.product.specs.slice(0,2).map(spec=>spec.label).join(' · ')}</small>
        {!!item.product.reasons?.length && <p className="ai-build__reason">{item.product.reasons.join(' ')}</p>}
        {!!(details.length || decision?.matchedRequirements.length || evidence.length) && <details className="ai-build__decision">
          <summary>Căn cứ và giới hạn</summary>
          {!!decision?.matchedRequirements.length && <p>Tác vụ liên quan · {decision.matchedRequirements.join(', ')}</p>}
          {details.map(text => <p key={text}>{text}</p>)}
          {!!evidence.length && <p>Nguồn · {evidence.join(', ')}</p>}
        </details>}
      </div>
      <div className="ai-build__price"><strong>{formatVND(item.product.price*item.quantity)}</strong><Link to={item.product.url}>Chi tiết <ArrowUpRight size={13}/></Link></div>
    </li>})}</ol>}
    <section className="ai-build__fit" aria-label="Vì sao cấu hình này phù hợp">
      <h4>Vì sao cấu hình này phù hợp?</h4>
      {!!workloadLabels?.length && <p className="ai-build__fit-workloads">Phục vụ {workloadLabels.join(' · ')}</p>}
      {!!fitReasons.length && <ul>{fitReasons.map(reason => <li key={reason.title}>
        <strong>{reason.title}</strong><p>{reason.detail}</p>
      </li>)}</ul>}
      <p>{build.summary || `Tổng giá ${formatVND(build.total)} nằm trong ngân sách ${formatVND(build.budget)}.`}</p>
    </section>
    <details className="ai-build__checks">
      <summary><span>{pending ? <TriangleAlert size={17}/> : <Check size={17}/>} Kiểm tra tương thích{pending ? ` · ${pending} mục cần xác minh` : ''}</span><ChevronDown size={16}/></summary>
      <ul>{build.checks.map(check=><li key={check.label}><span className={check.status==='passed'?'is-passed':''}>{check.status==='passed'?<Check size={14}/>:<TriangleAlert size={14}/>}</span><div><strong>{check.label}</strong><p>{check.detail}</p></div></li>)}</ul>
    </details>
    {!!(build.evidence?.length || build.benchmarks?.length) && <details className="ai-build__sources">
      <summary>Nguồn yêu cầu và benchmark</summary>
      {build.evidence?.map(source => <p key={source.id}><strong>{source.id} · {source.sourceUrl
        ? <a href={source.sourceUrl} target="_blank" rel="noreferrer">{source.title}</a> : source.title}</strong> {source.note}</p>)}
      {build.benchmarks?.map(sample => <p key={sample.evidenceId}><a href={sample.sourceUrl} target="_blank" rel="noreferrer">{sample.evidenceId} · {sample.testName}</a>
        {' · '}{sample.hardwareModel} · {sample.score} {sample.unit} · v{sample.softwareVersion}</p>)}
    </details>}
    <footer className="ai-build__footer"><span>{items.some(item=>item.product.demoCatalog) ? 'Cấu hình có giá và tồn kho mẫu để thử chọn linh kiện; cần xác nhận giá bán và hàng thực tế. ' : 'Giá và tồn kho tại thời điểm tư vấn. '}Chưa bao gồm màn hình, thiết bị ngoại vi và hệ điều hành.</span><button type="button" onClick={()=>{
      const text=items.map(item=>`${item.label}: ${item.product.name} × ${item.quantity} — ${formatVND(item.product.price*item.quantity)}`).join('\n')+`\nTổng: ${formatVND(build.total)}`
      const blob=new Blob([text],{type:'text/plain;charset=utf-8'});const url=URL.createObjectURL(blob)
      const link=document.createElement('a');link.href=url;link.download='cau-hinh-pixelcore.txt';link.click();URL.revokeObjectURL(url)
    }}>Lưu danh sách</button></footer>
  </section>
}
