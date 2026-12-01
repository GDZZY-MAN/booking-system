export interface QueueConfig { enabled:boolean; mode:'EMPLOYEE'|'SHOP' }
export interface ServiceProgress { bookingId:string; employeeId:number; serviceState:string; version:number; actualStartedAt:string|null; actualEndedAt:string|null; estimatedStartAt:string|null; estimatedEndAt:string|null; aheadCount:number; unknown:boolean; delayed:boolean }
export interface QueueTicket { id:string;slug:string;shopName:string;number:number;state:string;serviceName:string;durationMinutes:number;employeeId:number|null;employeeName:string;bookingId:string|null;customerName:string;contact:string;calledUntil:string|null;aheadCount:number;inServiceCount:number;estimatedStartAt:string|null;waitMinutes:number|null;unknown:boolean;createdAt:string }
export interface QueuePreview {enabled:boolean;mode:'EMPLOYEE'|'SHOP';aheadCount:number;inServiceCount:number;estimatedStartAt:string|null;waitMinutes:number|null;unknown:boolean;canJoin:boolean}
export interface QueueIssued {ticket:QueueTicket;viewToken:string}
export interface ServiceOrder {id:string;serviceName:string;employeeName:string;customerName:string;contact:string;startsAt:string;endsAt:string;source:string}
export interface ServiceSnapshot {orders:ServiceOrder[];services:import('./api').Offering[];employees:import('./api').Employee[];config:QueueConfig;tickets:QueueTicket[];bookings:ServiceProgress[]}
export interface ExtensionImpact {version:number;expectedEndAt:string;affected:{bookingId:string;customerName:string;originalStartAt:string;estimatedStartAt:string}[]}
export interface ServiceNotice {id:number;bookingId:string;body:string;seen:boolean;createdAt:string}
export const serviceStates:Record<string,string>={LEGACY:'原时段预约',WAITING:'待开始',CALLED:'已叫号',IN_SERVICE:'服务中',COMPLETED:'已完成',NO_SHOW:'已过号'}
export const queueStates:Record<string,string>={WAITING:'等待中',CALLED:'请到店，已叫号',IN_SERVICE:'服务中',COMPLETED:'已完成',CANCELLED:'已取消',NO_SHOW:'已过号',EXPIRED:'当日排队已结束'}
